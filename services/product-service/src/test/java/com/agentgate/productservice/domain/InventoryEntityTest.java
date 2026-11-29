package com.agentgate.productservice.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class InventoryEntityTest {

    @Test
    void addsAndRemovesStock() {
        InventoryEntity stock = new InventoryEntity(UUID.randomUUID(), 5);

        stock.adjust(3);
        stock.adjust(-8);

        assertEquals(0, stock.getQuantityOnHand());
    }

    @Test
    void refusesToGoBelowZero() {
        InventoryEntity stock = new InventoryEntity(UUID.randomUUID(), 2);

        InsufficientStockException ex = assertThrows(InsufficientStockException.class, () -> stock.adjust(-3));

        assertEquals(2, ex.getAvailable());
        assertEquals(3, ex.getRequested());
        assertEquals(2, stock.getQuantityOnHand());
    }

    @Test
    void rejectsZeroAndOverflow() {
        InventoryEntity stock = new InventoryEntity(UUID.randomUUID(), Integer.MAX_VALUE);

        assertThrows(IllegalArgumentException.class, () -> stock.adjust(0));
        assertThrows(IllegalArgumentException.class, () -> stock.adjust(1));
    }

    @Test
    void rejectsNegativeInitialQuantity() {
        assertThrows(IllegalArgumentException.class, () -> new InventoryEntity(UUID.randomUUID(), -1));
    }
}
