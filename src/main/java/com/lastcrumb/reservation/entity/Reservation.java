package com.lastcrumb.reservation.entity;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.restaurant.entity.Restaurant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "reservations")
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "restaurant_id", nullable = false)
    private Restaurant restaurant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationStatus status;

    @Column(name = "qr_token", unique = true, length = 128)
    private String qrToken;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 20)
    private PaymentStatus paymentStatus;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "hold_expires_at")
    private Instant holdExpiresAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "expired_reason", length = 20)
    private ExpiredReason expiredReason;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "expired_at")
    private Instant expiredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Reservation() {
    }

    public Reservation(
            User customer,
            Restaurant restaurant,
            String qrToken,
            String idempotencyKey,
            PaymentMethod paymentMethod) {
        this.customer = customer;
        this.restaurant = restaurant;
        this.status = ReservationStatus.RESERVED;
        this.qrToken = qrToken;
        this.paymentMethod = paymentMethod;
        this.paymentStatus = PaymentStatus.PENDING;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = Instant.now();
    }

    public static Reservation createHold(
            User customer,
            Restaurant restaurant,
            String idempotencyKey,
            PaymentMethod paymentMethod,
            Instant holdExpiresAt) {
        if (holdExpiresAt == null) {
            throw new IllegalArgumentException("holdExpiresAt is required for a hold");
        }
        Reservation r = new Reservation();
        r.customer = customer;
        r.restaurant = restaurant;
        r.status = ReservationStatus.HELD;
        r.qrToken = null;
        r.paymentMethod = paymentMethod;
        r.paymentStatus = PaymentStatus.PENDING;
        r.idempotencyKey = idempotencyKey;
        r.holdExpiresAt = holdExpiresAt;
        r.createdAt = Instant.now();
        return r;
    }

    public Long getId() {
        return id;
    }

    public User getCustomer() {
        return customer;
    }

    public Restaurant getRestaurant() {
        return restaurant;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public String getQrToken() {
        return qrToken;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public PaymentStatus getPaymentStatus() {
        return paymentStatus;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public Instant getHoldExpiresAt() {
        return holdExpiresAt;
    }

    public ExpiredReason getExpiredReason() {
        return expiredReason;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public Instant getExpiredAt() {
        return expiredAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
