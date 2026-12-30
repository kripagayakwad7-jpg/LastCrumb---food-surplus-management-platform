package com.lastcrumb.android.data.model;

import java.math.BigDecimal;

public class Reservation {

    public long id;
    public long customerId;
    public long listingId;
    public String listingTitle;
    public long restaurantId;
    public String restaurantName;
    public int qty;
    public BigDecimal unitPrice;
    public ReservationStatus status;
    public String qrToken;
    public String paymentMethod;
    public String paymentStatus;
    public String pickupDeadline;
    public String createdAt;
}
