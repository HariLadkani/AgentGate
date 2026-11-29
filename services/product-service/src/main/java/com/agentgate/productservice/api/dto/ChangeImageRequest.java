package com.agentgate.productservice.api.dto;

import jakarta.validation.constraints.Size;

/** A null or blank imageUrl removes the image. */
public record ChangeImageRequest(@Size(max = 2048) String imageUrl) {
}
