package com.agentgate.orderservice.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderEntityTest {

    @Test
    void pricesAreRoundedToCents() {
        OrderEntity order = newOrder();
        order.addLine("SKU-1", 2, new BigDecimal("10.005"));

        assertEquals(0, new BigDecimal("10.01").compareTo(order.getLines().get(0).getUnitPrice()));
        assertEquals(0, new BigDecimal("20.02").compareTo(order.getTotalAmount()));
    }

    @Test
    void walksTheHappyPath() {
        OrderEntity order = newOrder();
        order.addLine("SKU-1", 1, new BigDecimal("5.00"));

        order.confirmPayment();
        order.startFulfillment();
        order.markShipped();
        order.markDelivered();

        assertEquals(OrderStatus.DELIVERED, order.getStatus());
        assertThrows(InvalidOrderTransitionException.class, () -> order.cancel("too late"));
    }

    @Test
    void cancelsBeforeFulfillment() {
        OrderEntity order = newOrder();
        order.addLine("SKU-1", 1, new BigDecimal("5.00"));

        order.cancel("  no longer needed  ");

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals("no longer needed", order.getCancellationReason());
    }

    @Test
    void cannotSkipToShipped() {
        OrderEntity order = newOrder();
        order.addLine("SKU-1", 1, new BigDecimal("5.00"));

        assertThrows(InvalidOrderTransitionException.class, order::markShipped);
    }

    private static OrderEntity newOrder() {
        return new OrderEntity(UUID.randomUUID(), "cust-1", "USD", null, "agent-1");
    }
}
