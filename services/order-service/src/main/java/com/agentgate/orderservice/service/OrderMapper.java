package com.agentgate.orderservice.service;

import com.agentgate.orderservice.api.dto.OrderLineResponse;
import com.agentgate.orderservice.api.dto.OrderResponse;
import com.agentgate.orderservice.domain.OrderEntity;

final class OrderMapper {

    private OrderMapper() {
    }

    static OrderResponse toResponse(OrderEntity order) {
        return new OrderResponse(
                order.getId(),
                order.getCustomerId(),
                order.getStatus(),
                order.getCurrency(),
                order.getTotalAmount(),
                order.getLines().stream()
                        .map(line -> new OrderLineResponse(
                                line.getId(),
                                line.getSku(),
                                line.getQuantity(),
                                line.getUnitPrice(),
                                line.getLineTotal()))
                        .toList(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getCreatedByAgentId(),
                order.getCancellationReason());
    }
}
