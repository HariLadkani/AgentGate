package com.agentgate.orderservice.service;

import com.agentgate.orderservice.api.dto.CreateOrderRequest;
import com.agentgate.orderservice.api.dto.OrderResponse;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Order use cases. The agent execution layer is the intended caller:
 * it authenticates an agent, then invokes these operations.
 */
public interface OrderService {

    CreateOrderResult create(CreateOrderRequest request, String idempotencyKey, String agentId);

    OrderResponse get(UUID orderId);

    Page<OrderResponse> list(String customerId, Pageable pageable);

    OrderResponse confirmPayment(UUID orderId);

    OrderResponse startFulfillment(UUID orderId);

    OrderResponse markShipped(UUID orderId);

    OrderResponse markDelivered(UUID orderId);

    OrderResponse cancel(UUID orderId, String reason);
}
