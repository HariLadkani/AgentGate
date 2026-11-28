package com.agentgate.orderservice.domain;

import java.util.UUID;

public class InvalidOrderTransitionException extends RuntimeException {

    private final UUID orderId;
    private final OrderStatus currentStatus;
    private final OrderStatus attemptedStatus;

    public InvalidOrderTransitionException(UUID orderId, OrderStatus currentStatus, OrderStatus attemptedStatus) {
        super("Cannot move order " + orderId + " from " + currentStatus + " to " + attemptedStatus);
        this.orderId = orderId;
        this.currentStatus = currentStatus;
        this.attemptedStatus = attemptedStatus;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public OrderStatus getCurrentStatus() {
        return currentStatus;
    }

    public OrderStatus getAttemptedStatus() {
        return attemptedStatus;
    }
}
