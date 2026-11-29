package com.agentgate.productservice.api.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

public record ChangePriceRequest(@NotNull @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal price) {
}
