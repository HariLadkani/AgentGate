package com.agentgate.orderservice.api.dto;

import com.agentgate.orderservice.domain.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(
        UUID id,
        String customerId,
        OrderStatus status,
        String currency,
        BigDecimal totalAmount,
        List<OrderLineResponse> lines,
        Instant createdAt,
        Instant updatedAt,
        String createdByAgentId,
        String cancellationReason) {
}
