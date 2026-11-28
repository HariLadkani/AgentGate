package com.agentgate.orderservice.api.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderLineResponse(
        UUID id,
        String sku,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal) {
}
