package com.lastcrumb.reservation.entity;

import com.lastcrumb.auth.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "cart_add_requests")
public class CartAddRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private User customer;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id", nullable = false)
    private Reservation reservation;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CartAddRequest() {
    }

    public CartAddRequest(User customer, String idempotencyKey, Reservation reservation) {
        this.customer = customer;
        this.idempotencyKey = idempotencyKey;
        this.reservation = reservation;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public User getCustomer() {
        return customer;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public Reservation getReservation() {
        return reservation;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
