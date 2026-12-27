package com.lastcrumb.reservation.dto;

import com.lastcrumb.reservation.entity.PaymentMethod;
import com.lastcrumb.reservation.entity.PaymentStatus;
import com.lastcrumb.reservation.entity.Reservation;
import com.lastcrumb.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Snapshot built inside the transaction so controllers never hit LazyInitializationException.
 */
public record ReservationResponse(
        Long id,
        Long customerId,
        Long listingId,
        String listingTitle,
        Long restaurantId,
        String restaurantName,
        int qty,
        BigDecimal unitPrice,
        ReservationStatus status,
        String qrToken,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        Instant pickupDeadline,
        Instant createdAt) {

    public static ReservationResponse from(Reservation reservation) {
        var listing = reservation.getListing();
        var restaurant = listing.getRestaurant();
        return new ReservationResponse(
                reservation.getId(),
                reservation.getCustomer().getId(),
                listing.getId(),
                listing.getTitle(),
                restaurant.getId(),
                restaurant.getName(),
                reservation.getQty(),
                reservation.getUnitPrice(),
                reservation.getStatus(),
                reservation.getQrToken(),
                reservation.getPaymentMethod(),
                reservation.getPaymentStatus(),
                listing.getPickupDeadline(),
                reservation.getCreatedAt());
    }
}
