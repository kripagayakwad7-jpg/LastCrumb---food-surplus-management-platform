package com.lastcrumb.android.data.model;

import java.math.BigDecimal;
import java.util.List;

public class PickupVerification {

    public long reservationId;
    public Long listingId;
    public String listingTitle;
    public int qty;
    public BigDecimal unitPrice;
    public BigDecimal totalAmount;
    public ReservationStatus status;
    public String paymentMethod;
    public String paymentStatus;
    public String pickupDeadline;
    public List<ReservationItem> items;
}
