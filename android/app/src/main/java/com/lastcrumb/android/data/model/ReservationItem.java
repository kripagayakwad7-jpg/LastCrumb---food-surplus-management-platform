package com.lastcrumb.android.data.model;

import java.math.BigDecimal;

public class ReservationItem {

    public long listingId;
    public String listingTitle;
    public int qty;
    public BigDecimal unitPrice;
    public BigDecimal lineTotal;
    public String pickupDeadline;
}
