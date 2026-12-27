package com.lastcrumb.reservation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfirmPickupRequest(
        @NotBlank(message = "qrToken is required")
        @Size(max = 128, message = "qrToken must be at most 128 characters")
        String qrToken) {
}
