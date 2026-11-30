package com.agentgate.productservice.domain;

import java.util.UUID;

public class ReservationConflictException extends RuntimeException {

    private final UUID orderId;

    public ReservationConflictException(UUID orderId, String message) {
        super(message);
        this.orderId = orderId;
    }

    public UUID getOrderId() {
        return orderId;
    }
}
