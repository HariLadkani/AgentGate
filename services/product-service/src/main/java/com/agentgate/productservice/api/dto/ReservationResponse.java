package com.agentgate.productservice.api.dto;

import com.agentgate.productservice.domain.ReservationStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReservationResponse(
        UUID orderId,
        ReservationStatus status,
        List<Line> lines,
        Instant createdAt,
        Instant releasedAt) {

    public record Line(String sku, int quantity, BigDecimal unitPrice) {
    }
}
