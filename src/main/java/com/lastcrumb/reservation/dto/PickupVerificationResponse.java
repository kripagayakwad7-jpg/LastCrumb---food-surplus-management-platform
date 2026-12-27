package com.lastcrumb.reservation.dto;

import com.lastcrumb.reservation.entity.PaymentMethod;
import com.lastcrumb.reservation.entity.PaymentStatus;
import com.lastcrumb.reservation.entity.Reservation;
import com.lastcrumb.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Read-only preview shown to restaurant staff after scanning a QR code, before collecting cash.
 */
public record PickupVerificationResponse(
        Long reservationId,
        Long listingId,
        String listingTitle,
        int qty,
        BigDecimal unitPrice,
        BigDecimal totalAmount,
        ReservationStatus status,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        Instant pickupDeadline) {

    public static PickupVerificationResponse from(Reservation reservation) {
        var listing = reservation.getListing();
        BigDecimal total = reservation.getUnitPrice().multiply(BigDecimal.valueOf(reservation.getQty()));
        return new PickupVerificationResponse(
                reservation.getId(),
                listing.getId(),
                listing.getTitle(),
                reservation.getQty(),
                reservation.getUnitPrice(),
                total,
                reservation.getStatus(),
                reservation.getPaymentMethod(),
                reservation.getPaymentStatus(),
                listing.getPickupDeadline());
    }
}
