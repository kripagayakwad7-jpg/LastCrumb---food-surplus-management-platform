package com.lastcrumb.reservation.dto;

import com.lastcrumb.reservation.entity.ExpiredReason;
import com.lastcrumb.reservation.entity.PaymentMethod;
import com.lastcrumb.reservation.entity.PaymentStatus;
import com.lastcrumb.reservation.entity.Reservation;
import com.lastcrumb.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/**
 * Snapshot built inside the transaction so controllers never hit LazyInitializationException.
 * Includes both full line items and summary fields for compact display.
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
        BigDecimal totalAmount,
        ReservationStatus status,
        String qrToken,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        Instant holdExpiresAt,
        ExpiredReason expiredReason,
        Instant pickupDeadline,
        Instant createdAt,
        List<ReservationItemResponse> items) {

    public static ReservationResponse from(Reservation reservation, List<ReservationItemResponse> items) {
        var restaurant = reservation.getRestaurant();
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
        String summaryTitle = summarizeTitle(items);

        return new ReservationResponse(
                reservation.getId(),
                reservation.getCustomer().getId(),
                firstListingId,
                summaryTitle,
                restaurant.getId(),
                restaurant.getName(),
                totalQty,
                singleUnitPrice,
                totalAmount,
                reservation.getStatus(),
                reservation.getQrToken(),
                reservation.getPaymentMethod(),
                reservation.getPaymentStatus(),
                reservation.getHoldExpiresAt(),
                reservation.getExpiredReason(),
                earliestDeadline,
                reservation.getCreatedAt(),
                items);
    }

    static String summarizeTitle(List<ReservationItemResponse> items) {
        if (items.isEmpty()) {
            return "";
        }
        if (items.size() == 1) {
            return items.getFirst().listingTitle();
        }
        return items.getFirst().listingTitle() + " + " + (items.size() - 1) + " more";
    }
}
