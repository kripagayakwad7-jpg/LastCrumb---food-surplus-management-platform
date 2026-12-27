package com.lastcrumb.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(unique = true, length = 20)
    private String phone;

    @Column(name = "phone_verified", nullable = false)
    private boolean phoneVerified;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role;

    @Column(name = "is_blocked", nullable = false)
    private boolean blocked;

    @Column(name = "blocked_until")
    private Instant blockedUntil;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected User() {
    }

    public static String normalizeEmail(String email) {
        if (email == null) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public User(String email, String passwordHash, String phone, UserRole role) {
        this.email = normalizeEmail(email);
        this.passwordHash = passwordHash;
        this.phone = (phone == null || phone.isBlank()) ? null : phone.trim();
        this.role = role;
        this.phoneVerified = false;
        this.blocked = false;
        this.createdAt = Instant.now();
    }

    public boolean isEligibleToReserve(Instant now) {
        if (deletedAt != null || blocked) {
            return false;
        }
        return blockedUntil == null || !blockedUntil.isAfter(now);
    }

    public void applyTemporaryBlock(Instant until) {
        if (this.blockedUntil == null || until.isAfter(this.blockedUntil)) {
            this.blockedUntil = until;
        }
    }

    /**
     * Decision 5: preserve historical rows for reservations/analytics while removing PII.
     */
    public void softDeleteAndAnonymize(String unusablePasswordHash, Instant now) {
        if (this.id == null) {
            throw new IllegalStateException("Cannot anonymize a transient user without an id");
        }
        this.email = "deleted-" + this.id + "@deleted.local";
        this.passwordHash = unusablePasswordHash;
        this.phone = null;
        this.phoneVerified = false;
        this.blocked = true;
        this.deletedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getPhone() {
        return phone;
    }

    public boolean isPhoneVerified() {
        return phoneVerified;
    }

    public UserRole getRole() {
        return role;
    }

    public boolean isBlocked() {
        return blocked;
    }

    public Instant getBlockedUntil() {
        return blockedUntil;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
