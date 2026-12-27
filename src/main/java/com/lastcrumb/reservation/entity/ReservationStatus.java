package com.lastcrumb.reservation.entity;

public enum ReservationStatus {
    RESERVED,
    COMPLETED,
    CANCELLED,
    EXPIRED;

    public boolean isFinal() {
        return this != RESERVED;
    }
}
