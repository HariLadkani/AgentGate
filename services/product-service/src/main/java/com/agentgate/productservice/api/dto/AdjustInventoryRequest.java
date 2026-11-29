package com.agentgate.productservice.api.dto;

import jakarta.validation.constraints.NotNull;

/** Positive delta adds stock, negative removes it. */
public record AdjustInventoryRequest(@NotNull Integer delta) {
}
