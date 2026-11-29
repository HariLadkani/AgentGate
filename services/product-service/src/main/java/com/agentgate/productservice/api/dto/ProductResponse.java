package com.agentgate.productservice.api.dto;

import com.agentgate.productservice.domain.ProductStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ProductResponse(
        UUID id,
        String sku,
        String name,
        String description,
        BigDecimal price,
        String currency,
        String imageUrl,
        ProductStatus status,
        int quantityOnHand,
        Instant createdAt,
        Instant updatedAt) {
}
