package com.lastcrumb.reservation.dto;

import com.lastcrumb.reservation.entity.ReservationItem;
import java.math.BigDecimal;
import java.time.Instant;

public record ReservationItemResponse(
        Long listingId,
        String listingTitle,
        int qty,
        BigDecimal unitPrice,
        BigDecimal lineTotal,
        Instant pickupDeadline) {

    public static ReservationItemResponse from(ReservationItem item) {
        var listing = item.getListing();
        BigDecimal lineTotal = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQty()));
        return new ReservationItemResponse(
                listing.getId(),
                listing.getTitle(),
                item.getQty(),
                item.getUnitPrice(),
                lineTotal,
                listing.getPickupDeadline());
    }
}
