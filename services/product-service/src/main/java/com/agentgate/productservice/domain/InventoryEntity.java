package com.agentgate.productservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inventory")
public class InventoryEntity {

    @Id
    @Column(name = "product_id")
    private UUID productId;

    @Column(name = "quantity_on_hand", nullable = false)
    private int quantityOnHand;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InventoryEntity() {
    }

    public InventoryEntity(UUID productId, int initialQuantity) {
        if (initialQuantity < 0) {
            throw new IllegalArgumentException("Initial quantity cannot be negative");
        }
        this.productId = productId;
        this.quantityOnHand = initialQuantity;
        this.updatedAt = Instant.now();
    }

    public void adjust(int delta) {
        if (delta == 0) {
            throw new IllegalArgumentException("Adjustment must not be zero");
        }
        long next = (long) quantityOnHand + delta;
        if (next < 0) {
            throw new InsufficientStockException(quantityOnHand, -delta);
        }
        if (next > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Quantity is too large");
        }
        this.quantityOnHand = (int) next;
        this.updatedAt = Instant.now();
    }

    public UUID getProductId() {
        return productId;
    }

    public int getQuantityOnHand() {
        return quantityOnHand;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
