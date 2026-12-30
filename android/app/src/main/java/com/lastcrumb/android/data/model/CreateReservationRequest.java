package com.lastcrumb.android.data.model;

public class CreateReservationRequest {

    public final long listingId;
    public final int qty;
    public final String idempotencyKey;

    public CreateReservationRequest(long listingId, int qty, String idempotencyKey) {
        this.listingId = listingId;
        this.qty = qty;
        this.idempotencyKey = idempotencyKey;
    }
}
