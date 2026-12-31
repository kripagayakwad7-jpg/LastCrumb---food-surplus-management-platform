package com.lastcrumb.reservation.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AddCartItemRequest(
        @NotNull(message = "listingId is required")
        Long listingId,
        @Min(value = 1, message = "qty must be at least 1")
        int qty,
        @Size(max = 128, message = "idempotencyKey must be at most 128 characters")
        String idempotencyKey) {
}
