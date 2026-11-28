package com.agentgate.orderservice.api;

import com.agentgate.orderservice.api.dto.CancelOrderRequest;
import com.agentgate.orderservice.api.dto.CreateOrderRequest;
import com.agentgate.orderservice.api.dto.OrderResponse;
import com.agentgate.orderservice.service.CreateOrderResult;
import com.agentgate.orderservice.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @Operation(summary = "Create an order")
    public ResponseEntity<OrderResponse> create(
            @Valid @RequestBody CreateOrderRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-Agent-Id", required = false) String agentId) {
        CreateOrderResult result = orderService.create(request, idempotencyKey, agentId);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(result.order().id())
                .toUri();
        if (result.created()) {
            return ResponseEntity.created(location).body(result.order());
        }
        return ResponseEntity.ok().location(location).body(result.order());
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "Get an order")
    public OrderResponse get(@PathVariable UUID orderId) {
        return orderService.get(orderId);
    }

    @GetMapping
    @Operation(summary = "List orders, optionally for one customer")
    public Page<OrderResponse> list(
            @RequestParam(required = false) String customerId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return orderService.list(customerId, pageable);
    }

    @PostMapping("/{orderId}/confirm-payment")
    @Operation(summary = "Mark an order paid")
    public OrderResponse confirmPayment(@PathVariable UUID orderId) {
        return orderService.confirmPayment(orderId);
    }

    @PostMapping("/{orderId}/start-fulfillment")
    @Operation(summary = "Start fulfillment")
    public OrderResponse startFulfillment(@PathVariable UUID orderId) {
        return orderService.startFulfillment(orderId);
    }

    @PostMapping("/{orderId}/ship")
    @Operation(summary = "Mark an order shipped")
    public OrderResponse ship(@PathVariable UUID orderId) {
        return orderService.markShipped(orderId);
    }

    @PostMapping("/{orderId}/deliver")
    @Operation(summary = "Mark an order delivered")
    public OrderResponse deliver(@PathVariable UUID orderId) {
        return orderService.markDelivered(orderId);
    }

    @PostMapping("/{orderId}/cancel")
    @Operation(summary = "Cancel an order")
    public OrderResponse cancel(
            @PathVariable UUID orderId,
            @Valid @RequestBody(required = false) CancelOrderRequest request) {
        String reason = request == null ? null : request.reason();
        return orderService.cancel(orderId, reason);
    }
}
