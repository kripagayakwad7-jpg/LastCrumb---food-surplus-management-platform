package com.lastcrumb.reservation.service;

import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.notification.Notifier;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.reservation.entity.ExpiredReason;
import com.lastcrumb.reservation.entity.ReservationItem;
import com.lastcrumb.reservation.entity.ReservationStatus;
import com.lastcrumb.reservation.repository.ReservationItemRepository;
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
 * Single responsibility: expire overdue multi-item checkout holds (no no-show penalty) and overdue
 * placed reservations (counts toward the 3-in-30-day 7-day block), restoring stock once per item.
 */
@Service
public class ReservationExpiryService {

    private static final Logger log = LoggerFactory.getLogger(ReservationExpiryService.class);

    private final ReservationRepository reservationRepository;
    private final ReservationItemRepository reservationItemRepository;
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
            ReservationItemRepository reservationItemRepository,
            FoodListingRepository foodListingRepository,
            UserRepository userRepository,
            Notifier notifier,
            TransactionTemplate transactionTemplate,
            @Value("${lastcrumb.reservation.no-show-threshold:3}") int noShowThreshold,
            @Value("${lastcrumb.reservation.no-show-window-days:30}") long noShowWindowDays,
            @Value("${lastcrumb.reservation.no-show-block-days:7}") long noShowBlockDays) {
        this.reservationRepository = reservationRepository;
        this.reservationItemRepository = reservationItemRepository;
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
        int expiredCount = 0;

        // 1. Expire unplaced HELD carts (no no-show penalty).
        List<ExpiredCandidate> holdCandidates = reservationRepository.findExpiredHoldCandidates(now);
        for (ExpiredCandidate candidate : holdCandidates) {
            Boolean expired;
            try {
                expired = transactionTemplate.execute(status -> expireSingleHold(candidate, now));
            } catch (Exception ex) {
                log.error("Failed to expire hold id={}", candidate.id(), ex);
                continue;
            }
            if (Boolean.TRUE.equals(expired)) {
                expiredCount++;
            }
        }

        // 2. Expire placed RESERVED orders whose earliest item deadline passed.
        List<ExpiredCandidate> candidates = reservationRepository.findExpiredCandidates(now);
        for (ExpiredCandidate candidate : candidates) {
            Boolean blockedForNoShow;
            try {
                blockedForNoShow = transactionTemplate.execute(status -> expireSingle(candidate, now));
            } catch (Exception ex) {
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

    private Boolean expireSingleHold(ExpiredCandidate candidate, Instant now) {
        int updated = reservationRepository.markExpiredIfHeld(candidate.id(), now);
        if (updated != 1) {
            return Boolean.FALSE;
        }
        restoreAllItems(candidate.id());
        return Boolean.TRUE;
    }

    private void notifySafely(Long customerId, boolean blockedForNoShow) {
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

    private Boolean expireSingle(ExpiredCandidate candidate, Instant now) {
        int updated = reservationRepository.markExpiredIfReserved(candidate.id(), now);
        if (updated != 1) {
            return null;
        }

        restoreAllItems(candidate.id());

        long recentMisses = reservationRepository
                .countByCustomerIdAndStatusAndExpiredReasonAndExpiredAtGreaterThanEqual(
                        candidate.customerId(),
                        ReservationStatus.EXPIRED,
                        ExpiredReason.PICKUP_MISSED,
                        now.minus(noShowWindow));
        if (recentMisses >= noShowThreshold) {
            userRepository.findById(candidate.customerId())
                    .ifPresent(user -> user.applyTemporaryBlock(now.plus(noShowBlockDuration)));
            return Boolean.TRUE;
        }
        return Boolean.FALSE;
    }

    private void restoreAllItems(Long reservationId) {
        List<ReservationItem> items = reservationItemRepository.findByReservationIdWithListing(reservationId);
        for (ReservationItem item : items) {
            foodListingRepository.restoreStock(item.getListing().getId(), item.getQty());
        }
    }
}
