package com.agentgate.productservice.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Stock held for one order. Lines record what was taken from inventory so release can put back exactly that. */
@Entity
@Table(name = "stock_reservations")
public class StockReservationEntity {

    @Id
    @Column(name = "order_id")
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "released_at")
    private Instant releasedAt;

    @OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<StockReservationLineEntity> lines = new ArrayList<>();

    protected StockReservationEntity() {
    }

    private StockReservationEntity(UUID orderId, ReservationStatus status) {
        this.orderId = orderId;
        this.status = status;
        this.createdAt = Instant.now();
        this.releasedAt = status == ReservationStatus.RELEASED ? createdAt : null;
    }

    public static StockReservationEntity reserve(UUID orderId) {
        return new StockReservationEntity(orderId, ReservationStatus.RESERVED);
    }

    /** Records that the order was released before any stock was reserved for it. */
    public static StockReservationEntity releasedWithoutStock(UUID orderId) {
        return new StockReservationEntity(orderId, ReservationStatus.RELEASED);
    }

    public void addLine(UUID productId, String sku, int quantity, BigDecimal unitPrice) {
        if (status != ReservationStatus.RESERVED) {
            throw new IllegalStateException("Cannot add lines to a released reservation");
        }
        if (quantity < 1) {
            throw new IllegalArgumentException("Quantity must be at least 1");
        }
        lines.add(new StockReservationLineEntity(UUID.randomUUID(), this, productId, sku, quantity, unitPrice));
    }

    public void release() {
        if (status == ReservationStatus.RELEASED) {
            throw new IllegalStateException("Reservation for order " + orderId + " is already released");
        }
        this.status = ReservationStatus.RELEASED;
        this.releasedAt = Instant.now();
    }

    public UUID getOrderId() {
        return orderId;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getReleasedAt() {
        return releasedAt;
    }

    public List<StockReservationLineEntity> getLines() {
        return Collections.unmodifiableList(lines);
    }
}
