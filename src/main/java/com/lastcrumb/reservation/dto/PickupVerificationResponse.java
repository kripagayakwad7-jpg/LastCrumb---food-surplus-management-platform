package com.lastcrumb.reservation.dto;

import com.lastcrumb.reservation.entity.PaymentMethod;
import com.lastcrumb.reservation.entity.PaymentStatus;
import com.lastcrumb.reservation.entity.Reservation;
import com.lastcrumb.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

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
        Instant pickupDeadline,
        List<ReservationItemResponse> items) {

    public static PickupVerificationResponse from(
            Reservation reservation, List<ReservationItemResponse> items) {
        int totalQty = items.stream().mapToInt(ReservationItemResponse::qty).sum();
        BigDecimal totalAmount = items.stream()
                .map(ReservationItemResponse::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Instant earliestDeadline = items.stream()
                .map(ReservationItemResponse::pickupDeadline)
                .filter(d -> d != null)
                .min(Comparator.naturalOrder())
                .orElse(null);

        Long firstListingId = items.isEmpty() ? null : items.getFirst().listingId();
        BigDecimal singleUnitPrice = items.size() == 1 ? items.getFirst().unitPrice() : null;
        String summaryTitle = ReservationResponse.summarizeTitle(items);

        return new PickupVerificationResponse(
                reservation.getId(),
                firstListingId,
                summaryTitle,
                totalQty,
                singleUnitPrice,
                totalAmount,
                reservation.getStatus(),
                reservation.getPaymentMethod(),
                reservation.getPaymentStatus(),
                earliestDeadline,
                items);
    }
}
