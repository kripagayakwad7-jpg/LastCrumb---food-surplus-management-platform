package com.lastcrumb.restaurant.dto;

import com.lastcrumb.restaurant.entity.Restaurant;
import com.lastcrumb.restaurant.entity.RestaurantStatus;
import java.time.Instant;
import java.time.LocalTime;

/**
 * Snapshot built inside the transaction so controllers never hit LazyInitializationException.
 */
public record RestaurantResponse(
        Long id,
        Long ownerId,
        String name,
        String address,
        LocalTime openingTime,
        LocalTime closingTime,
        Double latitude,
        Double longitude,
        RestaurantStatus status,
        Instant approvedAt,
        Long approvedById,
        Instant createdAt) {

    public static RestaurantResponse from(Restaurant restaurant) {
        Long approvedById = restaurant.getApprovedBy() == null ? null : restaurant.getApprovedBy().getId();
        return new RestaurantResponse(
                restaurant.getId(),
                restaurant.getOwner().getId(),
                restaurant.getName(),
                restaurant.getAddress(),
                restaurant.getOpeningTime(),
                restaurant.getClosingTime(),
                restaurant.getLatitude(),
                restaurant.getLongitude(),
                restaurant.getStatus(),
                restaurant.getApprovedAt(),
                approvedById,
                restaurant.getCreatedAt());
    }
}
