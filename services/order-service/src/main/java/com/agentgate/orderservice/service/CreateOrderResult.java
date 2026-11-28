package com.agentgate.orderservice.service;

import com.agentgate.orderservice.api.dto.OrderResponse;

public record CreateOrderResult(OrderResponse order, boolean created) {
}
