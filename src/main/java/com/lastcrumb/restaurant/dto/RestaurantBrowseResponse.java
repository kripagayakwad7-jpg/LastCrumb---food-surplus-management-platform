package com.lastcrumb.restaurant.dto;

import java.time.LocalTime;

public record RestaurantBrowseResponse(
        Long id,
        String name,
        String address,
        LocalTime openingTime,
        LocalTime closingTime,
        Double latitude,
        Double longitude,
        AvailabilityStatus availabilityStatus,
        long availableCount) {
}
