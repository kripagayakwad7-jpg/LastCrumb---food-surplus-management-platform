package com.lastcrumb.android.data.model;

import java.math.BigDecimal;
import java.util.List;

public class Reservation {

    public long id;
    public long customerId;
    public Long listingId;
    public String listingTitle;
    public long restaurantId;
    public String restaurantName;
    public int qty;
    public BigDecimal unitPrice;
    public BigDecimal totalAmount;
    public ReservationStatus status;
    public String qrToken;
    public String paymentMethod;
    public String paymentStatus;
    public String holdExpiresAt;
    public String expiredReason;
    public String pickupDeadline;
    public String createdAt;
    public List<ReservationItem> items;
}
