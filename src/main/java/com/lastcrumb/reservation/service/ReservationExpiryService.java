package com.lastcrumb.reservation.service;

import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.notification.Notifier;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.reservation.entity.ReservationStatus;
import com.lastcrumb.reservation.repository.ReservationRepository;
import com.lastcrumb.reservation.repository.ReservationRepository.ExpiredCandidate;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Single responsibility: expire overdue reservations, restore stock once (Decision 3),
 * and apply a 7-day temporary block after 3 misses within 30 days (Decision 2).
 */
@Service
public class ReservationExpiryService {

    private static final Logger log = LoggerFactory.getLogger(ReservationExpiryService.class);

    private final ReservationRepository reservationRepository;
    private final FoodListingRepository foodListingRepository;
    private final UserRepository userRepository;
    private final Notifier notifier;
    private final TransactionTemplate transactionTemplate;
    private final int noShowThreshold;
    private final long noShowWindowDays;
    private final long noShowBlockDays;
    private final Duration noShowWindow;
    private final Duration noShowBlockDuration;

    public ReservationExpiryService(
            ReservationRepository reservationRepository,
            FoodListingRepository foodListingRepository,
            UserRepository userRepository,
            Notifier notifier,
            TransactionTemplate transactionTemplate,
            @Value("${lastcrumb.reservation.no-show-threshold:3}") int noShowThreshold,
            @Value("${lastcrumb.reservation.no-show-window-days:30}") long noShowWindowDays,
            @Value("${lastcrumb.reservation.no-show-block-days:7}") long noShowBlockDays) {
        this.reservationRepository = reservationRepository;
        this.foodListingRepository = foodListingRepository;
        this.userRepository = userRepository;
        this.notifier = notifier;
        this.transactionTemplate = transactionTemplate;
        this.noShowThreshold = noShowThreshold;
        this.noShowWindowDays = noShowWindowDays;
        this.noShowBlockDays = noShowBlockDays;
        this.noShowWindow = Duration.ofDays(noShowWindowDays);
        this.noShowBlockDuration = Duration.ofDays(noShowBlockDays);
    }

    @Scheduled(fixedDelayString = "${lastcrumb.reservation.expiry-check-interval-ms:60000}")
    public int expireOverdueReservations() {
        Instant now = Instant.now();
        List<ExpiredCandidate> candidates = reservationRepository.findExpiredCandidates(now);
        int expiredCount = 0;

        for (ExpiredCandidate candidate : candidates) {
            Boolean blockedForNoShow;
            try {
                blockedForNoShow = transactionTemplate.execute(status -> expireSingle(candidate, now));
            } catch (Exception ex) {
                // One bad record must never stop the rest of the expiry batch.
                log.error("Failed to expire reservation id={}", candidate.id(), ex);
                continue;
            }

            if (blockedForNoShow != null) {
                expiredCount++;
                notifySafely(candidate.customerId(), blockedForNoShow);
            }
        }
        return expiredCount;
    }

    private void notifySafely(Long customerId, boolean blockedForNoShow) {
        // Notify outside the DB transaction so external providers never hold locks or break the batch.
        String msg = blockedForNoShow
                ? String.format(
                        "Your reservation expired. Because you missed %d pickups in %d days, "
                                + "new reservations are paused for %d days.",
                        noShowThreshold, noShowWindowDays, noShowBlockDays)
                : "Your reservation expired because the pickup deadline passed.";
        try {
            notifier.send(customerId, msg);
        } catch (Exception ex) {
            log.warn("Failed to send expiry notification to userId={}", customerId, ex);
        }
    }

    /**
     * Returns null if another request already finalized the reservation; otherwise returns whether
     * the customer crossed the no-show threshold and received a 7-day block.
     */
    private Boolean expireSingle(ExpiredCandidate candidate, Instant now) {
        int updated = reservationRepository.markExpiredIfReserved(candidate.id(), now);
        if (updated != 1) {
            return null;
        }

        // Decision 3: restore stock so available_qty reflects truly unsold food.
        foodListingRepository.restoreStock(candidate.listingId(), candidate.qty());

        // Decision 2: count EXPIRED rows within the rolling 30-day window.
        long recentMisses = reservationRepository.countByCustomerIdAndStatusAndExpiredAtGreaterThanEqual(
                candidate.customerId(), ReservationStatus.EXPIRED, now.minus(noShowWindow));
        if (recentMisses >= noShowThreshold) {
            userRepository.findById(candidate.customerId())
                    .ifPresent(user -> user.applyTemporaryBlock(now.plus(noShowBlockDuration)));
            return Boolean.TRUE;
        }
        return Boolean.FALSE;
    }
}
