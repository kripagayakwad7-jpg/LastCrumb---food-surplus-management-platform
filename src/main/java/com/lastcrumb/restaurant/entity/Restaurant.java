package com.lastcrumb.restaurant.entity;

import com.lastcrumb.auth.entity.User;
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
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "restaurants")
public class Restaurant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 1:N in the database (Decision 4); single-outlet rule enforced in the v1 service layer.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 300)
    private String address;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RestaurantStatus status;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private User approvedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Restaurant() {
    }

    public Restaurant(User owner, String name, String address) {
        this.owner = owner;
        this.name = name;
        this.address = address;
        this.status = RestaurantStatus.PENDING;
        this.createdAt = Instant.now();
    }

    public void approve(User admin, Instant now) {
        if (this.status != RestaurantStatus.PENDING) {
            throw new IllegalStateException("Only PENDING restaurants can be approved");
        }
        this.status = RestaurantStatus.APPROVED;
        this.approvedBy = admin;
        this.approvedAt = now;
    }

    public void reject() {
        if (this.status != RestaurantStatus.PENDING) {
            throw new IllegalStateException("Only PENDING restaurants can be rejected");
        }
        this.status = RestaurantStatus.REJECTED;
    }

    public void resubmit(String name, String address) {
        if (this.status != RestaurantStatus.REJECTED) {
            throw new IllegalStateException("Only REJECTED restaurants can be resubmitted");
        }
        this.name = name;
        this.address = address;
        this.status = RestaurantStatus.PENDING;
        this.approvedAt = null;
        this.approvedBy = null;
    }

    public void suspend() {
        if (this.status != RestaurantStatus.APPROVED) {
            throw new IllegalStateException("Only APPROVED restaurants can be suspended");
        }
        this.status = RestaurantStatus.SUSPENDED;
    }

    public void reinstate() {
        if (this.status != RestaurantStatus.SUSPENDED) {
            throw new IllegalStateException("Only SUSPENDED restaurants can be reinstated");
        }
        this.status = RestaurantStatus.APPROVED;
    }

    public Long getId() {
        return id;
    }

    public User getOwner() {
        return owner;
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public RestaurantStatus getStatus() {
        return status;
    }

    public long getVersion() {
        return version;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public User getApprovedBy() {
        return approvedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
