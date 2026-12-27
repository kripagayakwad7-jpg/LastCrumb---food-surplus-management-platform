package com.lastcrumb.listing.dto;

import com.lastcrumb.listing.entity.FoodListing;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Snapshot built inside the transaction so controllers never hit LazyInitializationException.
 */
public record ListingResponse(
        Long id,
        Long restaurantId,
        String restaurantName,
        String title,
        String description,
        String allergens,
        BigDecimal price,
        int initialQty,
        int availableQty,
        Instant preparedAt,
        Instant pickupDeadline,
        long version,
        Instant createdAt) {

    public static ListingResponse from(FoodListing listing) {
        var restaurant = listing.getRestaurant();
        return new ListingResponse(
                listing.getId(),
                restaurant.getId(),
                restaurant.getName(),
                listing.getTitle(),
                listing.getDescription(),
                listing.getAllergens(),
                listing.getPrice(),
                listing.getInitialQty(),
                listing.getAvailableQty(),
                listing.getPreparedAt(),
                listing.getPickupDeadline(),
                listing.getVersion(),
                listing.getCreatedAt());
    }
}
