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
import java.time.LocalTime;

@Entity
@Table(name = "restaurants")
public class Restaurant {

    public static final LocalTime DEFAULT_OPENING_TIME = LocalTime.of(9, 0);
    public static final LocalTime DEFAULT_CLOSING_TIME = LocalTime.of(21, 0);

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

    @Column(name = "opening_time", nullable = false)
    private LocalTime openingTime;

    @Column(name = "closing_time", nullable = false)
    private LocalTime closingTime;

    @Column
    private Double latitude;

    @Column
    private Double longitude;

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
        this(owner, name, address, DEFAULT_OPENING_TIME, DEFAULT_CLOSING_TIME, null, null);
    }

    public Restaurant(
            User owner,
            String name,
            String address,
            LocalTime openingTime,
            LocalTime closingTime,
            Double latitude,
            Double longitude) {
        validateHoursAndLocation(openingTime, closingTime, latitude, longitude);
        this.owner = owner;
        this.name = name;
        this.address = address;
        this.openingTime = openingTime;
        this.closingTime = closingTime;
        this.latitude = latitude;
        this.longitude = longitude;
        this.status = RestaurantStatus.PENDING;
        this.createdAt = Instant.now();
    }

    /**
     * Evaluates whether a restaurant is open at {@code now}, supporting both daytime windows
     * (09:00-21:00) and overnight windows (18:00-02:00).
     */
    public static boolean isOpenAt(LocalTime openingTime, LocalTime closingTime, LocalTime now) {
        if (openingTime.isBefore(closingTime)) {
            return !now.isBefore(openingTime) && now.isBefore(closingTime);
        }
        if (openingTime.isAfter(closingTime)) {
            return !now.isBefore(openingTime) || now.isBefore(closingTime);
        }
        return false;
    }

    public static void validateHoursAndLocation(
            LocalTime openingTime, LocalTime closingTime, Double latitude, Double longitude) {
        if (openingTime == null || closingTime == null) {
            throw new IllegalArgumentException("openingTime and closingTime are required");
        }
        if (openingTime.equals(closingTime)) {
            throw new IllegalArgumentException("openingTime and closingTime cannot be the same");
        }
        if ((latitude == null) != (longitude == null)) {
            throw new IllegalArgumentException("latitude and longitude must be provided together");
        }
        if (latitude != null && (latitude < -90.0 || latitude > 90.0)) {
            throw new IllegalArgumentException("latitude must be between -90 and 90");
        }
        if (longitude != null && (longitude < -180.0 || longitude > 180.0)) {
            throw new IllegalArgumentException("longitude must be between -180 and 180");
        }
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
        resubmit(name, address, this.openingTime, this.closingTime, this.latitude, this.longitude);
    }

    public void resubmit(
            String name,
            String address,
            LocalTime openingTime,
            LocalTime closingTime,
            Double latitude,
            Double longitude) {
        if (this.status != RestaurantStatus.REJECTED) {
            throw new IllegalStateException("Only REJECTED restaurants can be resubmitted");
        }
        validateHoursAndLocation(openingTime, closingTime, latitude, longitude);
        this.name = name;
        this.address = address;
        this.openingTime = openingTime;
        this.closingTime = closingTime;
        this.latitude = latitude;
        this.longitude = longitude;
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

    public void updateOpeningHours(LocalTime openingTime, LocalTime closingTime) {
        validateHoursAndLocation(openingTime, closingTime, this.latitude, this.longitude);
        this.openingTime = openingTime;
        this.closingTime = closingTime;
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

    public LocalTime getOpeningTime() {
        return openingTime;
    }

    public LocalTime getClosingTime() {
        return closingTime;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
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
