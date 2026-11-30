package com.agentgate.orderservice.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** The unit price is not accepted from the caller. The product service supplies it when stock is reserved. */
public record OrderLineRequest(
        @NotBlank @Size(max = 64) String sku,
        @Positive int quantity) {
}
