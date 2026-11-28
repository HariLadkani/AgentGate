package com.agentgate.orderservice.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record OrderLineRequest(
        @NotBlank @Size(max = 64) String sku,
        @Positive int quantity,
        @NotNull @PositiveOrZero BigDecimal unitPrice) {
}
