package com.agentgate.orderservice.service;

import com.agentgate.orderservice.api.dto.CreateOrderRequest;
import com.agentgate.orderservice.api.dto.OrderLineRequest;
import com.agentgate.orderservice.api.dto.OrderResponse;
import com.agentgate.orderservice.client.ProductClient;
import com.agentgate.orderservice.domain.OrderEntity;
import com.agentgate.orderservice.domain.OrderNotFoundException;
import com.agentgate.orderservice.domain.OrderStatus;
import com.agentgate.orderservice.persistence.OrderRepository;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Creating and cancelling an order call the product service. Those calls run outside a database
 * transaction, so no connection is held while waiting on the network.
 *
 * Known gap: if this process stops after stock is reserved but before the order is saved,
 * the reservation stays behind with no order. Nothing cleans it up yet.
 */
@Service
public class OrderServiceImpl implements OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderServiceImpl.class);

    private final OrderRepository orders;
    private final ProductClient productClient;
    private final TransactionTemplate transaction;

    public OrderServiceImpl(
            OrderRepository orders, ProductClient productClient, PlatformTransactionManager transactionManager) {
        this.orders = orders;
        this.productClient = productClient;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public CreateOrderResult create(CreateOrderRequest request, String idempotencyKey, String agentId) {
        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("Order must contain at least one line");
        }
        String key = blankToNull(idempotencyKey);
        if (key != null && key.length() > 128) {
            throw new IllegalArgumentException("Idempotency-Key must be 128 characters or fewer");
        }
        String agent = blankToNull(agentId);
        if (agent != null && agent.length() > 64) {
            throw new IllegalArgumentException("X-Agent-Id must be 64 characters or fewer");
        }
        if (key != null) {
            Optional<OrderResponse> existing = findByIdempotencyKey(key);
            if (existing.isPresent()) {
                log.info("Reused order {} for idempotency key {}", existing.get().id(), key);
                return new CreateOrderResult(existing.get(), false);
            }
        }

        UUID orderId = UUID.randomUUID();
        String currency = request.currency().trim().toUpperCase(Locale.ROOT);
        Map<String, BigDecimal> prices = productClient.reserve(orderId, currency, request.lines());

        try {
            OrderResponse saved = transaction.execute(status -> {
                OrderEntity order = new OrderEntity(orderId, request.customerId().trim(), currency, key, agent);
                for (OrderLineRequest line : request.lines()) {
                    String sku = line.sku().trim();
                    order.addLine(sku, line.quantity(), prices.get(sku));
                }
                return OrderMapper.toResponse(orders.saveAndFlush(order));
            });
            log.info("Created order {} for customer {}", orderId, request.customerId().trim());
            return new CreateOrderResult(saved, true);
        } catch (RuntimeException ex) {
            releaseAfterFailedCreate(orderId);
            if (key != null && ex instanceof DataIntegrityViolationException) {
                // A concurrent request with the same Idempotency-Key saved its order first.
                Optional<OrderResponse> winner = findByIdempotencyKey(key);
                if (winner.isPresent()) {
                    return new CreateOrderResult(winner.get(), false);
                }
            }
            throw ex;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse get(UUID orderId) {
        return orders.findById(orderId)
                .map(OrderMapper::toResponse)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OrderResponse> list(String customerId, Pageable pageable) {
        Page<OrderEntity> page = customerId == null || customerId.isBlank()
                ? orders.findAll(pageable)
                : orders.findByCustomerId(customerId.trim(), pageable);
        return page.map(OrderMapper::toResponse);
    }

    @Override
    @Transactional
    public OrderResponse confirmPayment(UUID orderId) {
        return transition(orderId, OrderEntity::confirmPayment, "Confirmed payment");
    }

    @Override
    @Transactional
    public OrderResponse startFulfillment(UUID orderId) {
        return transition(orderId, OrderEntity::startFulfillment, "Started fulfillment");
    }

    @Override
    @Transactional
    public OrderResponse markShipped(UUID orderId) {
        return transition(orderId, OrderEntity::markShipped, "Shipped");
    }

    @Override
    @Transactional
    public OrderResponse markDelivered(UUID orderId) {
        return transition(orderId, OrderEntity::markDelivered, "Delivered");
    }

    /**
     * Cancels the order, then puts its stock back. Cancelling an already cancelled order only repeats
     * the stock release, so a caller can retry after the product service was unreachable.
     */
    @Override
    public OrderResponse cancel(UUID orderId, String reason) {
        OrderResponse cancelled = transaction.execute(status -> {
            OrderEntity order = orders.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
            if (order.getStatus() != OrderStatus.CANCELLED) {
                order.cancel(reason);
                orders.saveAndFlush(order);
                log.info("Cancelled order {}", orderId);
            }
            return OrderMapper.toResponse(order);
        });
        productClient.release(orderId);
        return cancelled;
    }

    private OrderResponse transition(UUID orderId, Consumer<OrderEntity> action, String event) {
        OrderEntity order = orders.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
        action.accept(order);
        orders.saveAndFlush(order);
        log.info("{} for order {}", event, orderId);
        return OrderMapper.toResponse(order);
    }

    private Optional<OrderResponse> findByIdempotencyKey(String key) {
        return transaction.execute(status -> orders.findByIdempotencyKey(key).map(OrderMapper::toResponse));
    }

    private void releaseAfterFailedCreate(UUID orderId) {
        try {
            productClient.release(orderId);
        } catch (RuntimeException releaseFailure) {
            log.error("Order {} was not saved and its reserved stock could not be released", orderId, releaseFailure);
        }
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
