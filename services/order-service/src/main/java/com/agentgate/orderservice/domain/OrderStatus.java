package com.agentgate.orderservice.domain;

public enum OrderStatus {
    CREATED,
    PAID,
    FULFILLING,
    SHIPPED,
    DELIVERED,
    CANCELLED;

    public boolean canTransitionTo(OrderStatus next) {
        return switch (this) {
            case CREATED -> next == PAID || next == CANCELLED;
            case PAID -> next == FULFILLING || next == CANCELLED;
            case FULFILLING -> next == SHIPPED;
            case SHIPPED -> next == DELIVERED;
            case DELIVERED, CANCELLED -> false;
        };
    }
}
