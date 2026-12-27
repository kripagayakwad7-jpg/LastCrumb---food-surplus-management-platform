package com.lastcrumb.listing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public record UpdateListingRequest(
        @NotNull(message = "version is required")
        @Min(value = 0, message = "version cannot be negative")
        Long version,

        @NotBlank(message = "title is required")
        @Size(max = 150, message = "title must be at most 150 characters")
        String title,

        String description,

        @Size(max = 300, message = "allergens must be at most 300 characters")
        String allergens,

        @NotNull(message = "price is required")
        @DecimalMin(value = "0.00", message = "price cannot be negative")
        @Digits(integer = 8, fraction = 2, message = "price must have at most 8 integer and 2 decimal digits")
        BigDecimal price,

        @NotNull(message = "availableQty is required")
        @Min(value = 0, message = "availableQty cannot be negative")
        Integer availableQty,

        @NotNull(message = "preparedAt is required")
        Instant preparedAt,

        @NotNull(message = "pickupDeadline is required")
        Instant pickupDeadline) {
}
