package com.lastcrumb.listing.entity;

import com.lastcrumb.restaurant.entity.Restaurant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

@Entity
@Table(name = "food_listings")
public class FoodListing {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "restaurant_id", nullable = false)
    private Restaurant restaurant;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 300)
    private String allergens;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "initial_qty", nullable = false)
    private int initialQty;

    @Column(name = "available_qty", nullable = false)
    private int availableQty;

    @Column(name = "prepared_at", nullable = false)
    private Instant preparedAt;

    @Column(name = "pickup_deadline", nullable = false)
    private Instant pickupDeadline;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected FoodListing() {
    }

    public FoodListing(
            Restaurant restaurant,
            String title,
            String description,
            String allergens,
            BigDecimal price,
            int initialQty,
            Instant preparedAt,
            Instant pickupDeadline) {
        if (initialQty <= 0) {
            throw new IllegalArgumentException("initialQty must be positive");
        }
        if (price.signum() < 0) {
            throw new IllegalArgumentException("price cannot be negative");
        }
        if (!pickupDeadline.isAfter(preparedAt)) {
            throw new IllegalArgumentException("pickupDeadline must be after preparedAt");
        }
        this.restaurant = restaurant;
        this.title = title;
        this.description = description;
        this.allergens = allergens;
        this.price = price;
        this.initialQty = initialQty;
        this.availableQty = initialQty;
        this.preparedAt = preparedAt;
        this.pickupDeadline = pickupDeadline;
        this.createdAt = Instant.now();
    }

    public long minutesLeft(Instant now) {
        return Math.max(0, Duration.between(now, pickupDeadline).toMinutes());
    }

    public Long getId() {
        return id;
    }

    public Restaurant getRestaurant() {
        return restaurant;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getAllergens() {
        return allergens;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getInitialQty() {
        return initialQty;
    }

    public int getAvailableQty() {
        return availableQty;
    }

    public Instant getPreparedAt() {
        return preparedAt;
    }

    public Instant getPickupDeadline() {
        return pickupDeadline;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
