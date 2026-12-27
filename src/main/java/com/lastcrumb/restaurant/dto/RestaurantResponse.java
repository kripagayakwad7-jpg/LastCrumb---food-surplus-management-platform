package com.lastcrumb.restaurant.dto;

import com.lastcrumb.restaurant.entity.Restaurant;
import com.lastcrumb.restaurant.entity.RestaurantStatus;
import java.time.Instant;

/**
 * Snapshot built inside the transaction so controllers never hit LazyInitializationException.
 */
public record RestaurantResponse(
        Long id,
        Long ownerId,
        String name,
        String address,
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
                restaurant.getStatus(),
                restaurant.getApprovedAt(),
                approvedById,
                restaurant.getCreatedAt());
    }
}
