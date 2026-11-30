package com.agentgate.productservice.service;

import com.agentgate.productservice.api.dto.ReservationResponse;
import com.agentgate.productservice.api.dto.ReserveStockRequest;
import com.agentgate.productservice.domain.InsufficientStockException;
import com.agentgate.productservice.domain.InventoryEntity;
import com.agentgate.productservice.domain.ProductEntity;
import com.agentgate.productservice.domain.ProductNotFoundException;
import com.agentgate.productservice.domain.ProductStatus;
import com.agentgate.productservice.domain.ProductUnavailableException;
import com.agentgate.productservice.domain.ReservationConflictException;
import com.agentgate.productservice.domain.ReservationStatus;
import com.agentgate.productservice.domain.StockReservationEntity;
import com.agentgate.productservice.domain.StockReservationLineEntity;
import com.agentgate.productservice.persistence.InventoryRepository;
import com.agentgate.productservice.persistence.ProductRepository;
import com.agentgate.productservice.persistence.StockReservationRepository;
import jakarta.persistence.EntityManager;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Holds and returns stock for orders. Each call is keyed by order id, so callers can retry it safely.
 * Inventory rows are always locked in SKU order, so two reservations for overlapping products cannot deadlock.
 */
@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

    private final ProductRepository products;
    private final InventoryRepository inventory;
    private final StockReservationRepository reservations;
    private final EntityManager entityManager;

    public ReservationService(
            ProductRepository products,
            InventoryRepository inventory,
            StockReservationRepository reservations,
            EntityManager entityManager) {
        this.products = products;
        this.inventory = inventory;
        this.reservations = reservations;
        this.entityManager = entityManager;
    }

    /** Reserves every line or none. Repeating the same request returns the existing reservation. */
    @Transactional
    public ReservationResponse reserve(ReserveStockRequest request) {
        UUID orderId = request.orderId();
        Map<String, Integer> requested = quantitiesBySku(request.lines());

        Optional<StockReservationEntity> existing = reservations.findById(orderId);
        if (existing.isPresent()) {
            return replay(existing.get(), requested);
        }

        String currency = request.currency().trim().toUpperCase(Locale.ROOT);
        Map<String, ProductEntity> productsBySku = new LinkedHashMap<>();
        for (String sku : requested.keySet()) {
            ProductEntity product = products.findBySku(sku).orElseThrow(() -> new ProductNotFoundException(sku));
            if (product.getStatus() != ProductStatus.ACTIVE) {
                throw new ProductUnavailableException(sku);
            }
            if (!product.getCurrency().equals(currency)) {
                throw new IllegalArgumentException(
                        "Product " + sku + " is priced in " + product.getCurrency() + ", not " + currency);
            }
            productsBySku.put(sku, product);
        }

        StockReservationEntity reservation = StockReservationEntity.reserve(orderId);
        for (ProductEntity product : productsBySku.values()) {
            int quantity = requested.get(product.getSku());
            InventoryEntity stock = lockStock(product.getId(), product.getSku());
            if (stock.getQuantityOnHand() < quantity) {
                throw new InsufficientStockException(product.getSku(), stock.getQuantityOnHand(), quantity);
            }
            stock.adjust(-quantity);
            reservation.addLine(product.getId(), product.getSku(), quantity, product.getPrice());
        }
        // persist, not save: save would merge over a reservation committed by a concurrent retry
        // instead of failing on the order_id primary key.
        entityManager.persist(reservation);
        entityManager.flush();
        log.info("Reserved stock for order {}: {}", orderId, requested);
        return toResponse(reservation);
    }

    /** Puts reserved stock back. Safe to repeat, and safe to call for an order that never reserved anything. */
    @Transactional
    public void release(UUID orderId) {
        Optional<StockReservationEntity> found = reservations.findForUpdate(orderId);
        if (found.isEmpty()) {
            entityManager.persist(StockReservationEntity.releasedWithoutStock(orderId));
            entityManager.flush();
            log.info("Recorded release for order {} before any stock was reserved", orderId);
            return;
        }
        StockReservationEntity reservation = found.get();
        if (reservation.getStatus() == ReservationStatus.RELEASED) {
            return;
        }
        List<StockReservationLineEntity> lines = reservation.getLines().stream()
                .sorted(Comparator.comparing(StockReservationLineEntity::getSku))
                .toList();
        for (StockReservationLineEntity line : lines) {
            lockStock(line.getProductId(), line.getSku()).adjust(line.getQuantity());
        }
        reservation.release();
        reservations.saveAndFlush(reservation);
        log.info("Released stock for order {}", orderId);
    }

    private ReservationResponse replay(StockReservationEntity existing, Map<String, Integer> requested) {
        UUID orderId = existing.getOrderId();
        if (existing.getStatus() == ReservationStatus.RELEASED) {
            throw new ReservationConflictException(
                    orderId, "Stock for order " + orderId + " was already released; use a new order id");
        }
        Map<String, Integer> reserved = existing.getLines().stream()
                .collect(Collectors.toMap(StockReservationLineEntity::getSku, StockReservationLineEntity::getQuantity));
        if (!reserved.equals(requested)) {
            throw new ReservationConflictException(
                    orderId, "Order " + orderId + " already has a reservation with different lines");
        }
        log.info("Reused reservation for order {}", orderId);
        return toResponse(existing);
    }

    private InventoryEntity lockStock(UUID productId, String sku) {
        return inventory.findForUpdate(productId)
                .orElseThrow(() -> new IllegalStateException("Product " + sku + " has no inventory row"));
    }

    private static Map<String, Integer> quantitiesBySku(List<ReserveStockRequest.Line> lines) {
        Map<String, Integer> quantities = new TreeMap<>();
        for (ReserveStockRequest.Line line : lines) {
            quantities.merge(line.sku().trim(), line.quantity(), Math::addExact);
        }
        return quantities;
    }

    private static ReservationResponse toResponse(StockReservationEntity reservation) {
        List<ReservationResponse.Line> lines = reservation.getLines().stream()
                .sorted(Comparator.comparing(StockReservationLineEntity::getSku))
                .map(line -> new ReservationResponse.Line(line.getSku(), line.getQuantity(), line.getUnitPrice()))
                .toList();
        return new ReservationResponse(
                reservation.getOrderId(),
                reservation.getStatus(),
                lines,
                reservation.getCreatedAt(),
                reservation.getReleasedAt());
    }
}
