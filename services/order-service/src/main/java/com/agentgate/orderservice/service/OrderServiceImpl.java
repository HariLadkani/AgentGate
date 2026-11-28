package com.agentgate.orderservice.service;

import com.agentgate.orderservice.api.dto.CreateOrderRequest;
import com.agentgate.orderservice.api.dto.OrderLineRequest;
import com.agentgate.orderservice.api.dto.OrderResponse;
import com.agentgate.orderservice.domain.OrderEntity;
import com.agentgate.orderservice.domain.OrderNotFoundException;
import com.agentgate.orderservice.persistence.OrderRepository;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderServiceImpl implements OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderServiceImpl.class);

    private final OrderRepository orders;

    public OrderServiceImpl(OrderRepository orders) {
        this.orders = orders;
    }

    @Override
    @Transactional
    public CreateOrderResult create(CreateOrderRequest request, String idempotencyKey, String agentId) {
        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("Order must contain at least one line");
        }
        String key = blankToNull(idempotencyKey);
        if (key != null && key.length() > 128) {
            throw new IllegalArgumentException("Idempotency-Key must be 128 characters or fewer");
        }
        String agent = blankToNull(agentId);
        if (agent != null && agent.length() > 64) {
            throw new IllegalArgumentException("X-Agent-Id must be 64 characters or fewer");
        }
        if (key != null) {
            var existing = orders.findByIdempotencyKey(key);
            if (existing.isPresent()) {
                log.info("Reused order {} for idempotency key {}", existing.get().getId(), key);
                return new CreateOrderResult(OrderMapper.toResponse(existing.get()), false);
            }
        }

        OrderEntity order = new OrderEntity(
                UUID.randomUUID(),
                request.customerId().trim(),
                request.currency().trim().toUpperCase(Locale.ROOT),
                key,
                agent);
        for (OrderLineRequest line : request.lines()) {
            order.addLine(line.sku().trim(), line.quantity(), line.unitPrice());
        }
        OrderEntity saved = orders.saveAndFlush(order);
        log.info("Created order {} for customer {}", saved.getId(), saved.getCustomerId());
        return new CreateOrderResult(OrderMapper.toResponse(saved), true);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse get(UUID orderId) {
        return orders.findById(orderId)
                .map(OrderMapper::toResponse)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OrderResponse> list(String customerId, Pageable pageable) {
        Page<OrderEntity> page = customerId == null || customerId.isBlank()
                ? orders.findAll(pageable)
                : orders.findByCustomerId(customerId.trim(), pageable);
        return page.map(OrderMapper::toResponse);
    }

    @Override
    @Transactional
    public OrderResponse confirmPayment(UUID orderId) {
        return transition(orderId, OrderEntity::confirmPayment, "Confirmed payment");
    }

    @Override
    @Transactional
    public OrderResponse startFulfillment(UUID orderId) {
        return transition(orderId, OrderEntity::startFulfillment, "Started fulfillment");
    }

    @Override
    @Transactional
    public OrderResponse markShipped(UUID orderId) {
        return transition(orderId, OrderEntity::markShipped, "Shipped");
    }

    @Override
    @Transactional
    public OrderResponse markDelivered(UUID orderId) {
        return transition(orderId, OrderEntity::markDelivered, "Delivered");
    }

    @Override
    @Transactional
    public OrderResponse cancel(UUID orderId, String reason) {
        return transition(orderId, order -> order.cancel(reason), "Cancelled");
    }

    private OrderResponse transition(UUID orderId, Consumer<OrderEntity> action, String event) {
        OrderEntity order = orders.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
        action.accept(order);
        orders.saveAndFlush(order);
        log.info("{} for order {}", event, orderId);
        return OrderMapper.toResponse(order);
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
