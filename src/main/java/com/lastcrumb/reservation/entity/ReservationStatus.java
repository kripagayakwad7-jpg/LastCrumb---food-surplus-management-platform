package com.lastcrumb.reservation.entity;

public enum ReservationStatus {
    HELD,
    RESERVED,
    COMPLETED,
    CANCELLED,
    EXPIRED;

    public boolean isActive() {
        return this == HELD || this == RESERVED;
    }

    public boolean isFinal() {
        return !isActive();
    }
}
