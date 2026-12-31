package com.lastcrumb.reservation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.notification.Notifier;
import com.lastcrumb.listing.entity.FoodListing;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.reservation.entity.ExpiredReason;
import com.lastcrumb.reservation.entity.PaymentMethod;
import com.lastcrumb.reservation.entity.Reservation;
import com.lastcrumb.reservation.entity.ReservationItem;
import com.lastcrumb.reservation.entity.ReservationStatus;
import com.lastcrumb.reservation.repository.ReservationItemRepository;
import com.lastcrumb.reservation.repository.ReservationRepository;
import com.lastcrumb.reservation.repository.ReservationRepository.ExpiredCandidate;
import com.lastcrumb.restaurant.entity.Restaurant;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class ReservationExpiryServiceTest {

    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private ReservationItemRepository reservationItemRepository;
    @Mock
    private FoodListingRepository foodListingRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private Notifier notifier;
    @Mock
    private PlatformTransactionManager transactionManager;

    private ReservationExpiryService service;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new ReservationExpiryService(
                reservationRepository,
                reservationItemRepository,
                foodListingRepository,
                userRepository,
                notifier,
                new TransactionTemplate(transactionManager),
                3,
                30,
                7);
    }

    @Test
    void continuesExpiringRemainingReservationsWhenOneFails() {
        ExpiredCandidate failing = new ExpiredCandidate(1L, 10L);
        ExpiredCandidate succeeding = new ExpiredCandidate(2L, 20L);
        when(reservationRepository.findExpiredHoldCandidates(any())).thenReturn(List.of());
        when(reservationRepository.findExpiredCandidates(any())).thenReturn(List.of(failing, succeeding));
        when(reservationRepository.markExpiredIfReserved(eq(1L), any()))
                .thenThrow(new RuntimeException("simulated db error"));
        when(reservationRepository.markExpiredIfReserved(eq(2L), any())).thenReturn(1);
        when(reservationItemRepository.findByReservationIdWithListing(2L))
                .thenReturn(List.of(item(2L, 200L, 2)));
        when(reservationRepository.countByCustomerIdAndStatusAndExpiredReasonAndExpiredAtGreaterThanEqual(
                eq(20L), eq(ReservationStatus.EXPIRED), eq(ExpiredReason.PICKUP_MISSED), any()))
                .thenReturn(1L);

        int expired = service.expireOverdueReservations();

        assertThat(expired).isEqualTo(1);
        verify(foodListingRepository).restoreStock(200L, 2);
        verify(notifier).send(eq(20L), any());
    }

    @Test
    void appliesSevenDayBlockAfterThreeMissesInThirtyDays() {
        ExpiredCandidate thirdMiss = new ExpiredCandidate(3L, 30L);
        User customer = new User("miss@example.com", "hashed", null, UserRole.CUSTOMER);
        when(reservationRepository.findExpiredHoldCandidates(any())).thenReturn(List.of());
        when(reservationRepository.findExpiredCandidates(any())).thenReturn(List.of(thirdMiss));
        when(reservationRepository.markExpiredIfReserved(eq(3L), any())).thenReturn(1);
        when(reservationItemRepository.findByReservationIdWithListing(3L))
                .thenReturn(List.of(item(3L, 300L, 1)));
        when(reservationRepository.countByCustomerIdAndStatusAndExpiredReasonAndExpiredAtGreaterThanEqual(
                eq(30L), eq(ReservationStatus.EXPIRED), eq(ExpiredReason.PICKUP_MISSED), any()))
                .thenReturn(3L);
        when(userRepository.findById(30L)).thenReturn(Optional.of(customer));

        int expired = service.expireOverdueReservations();

        assertThat(expired).isEqualTo(1);
        assertThat(customer.getBlockedUntil()).isNotNull();
        verify(notifier).send(eq(30L), eq(
                "Your reservation expired. Because you missed 3 pickups in 30 days, "
                        + "new reservations are paused for 7 days."));
    }

    @Test
    void expiresMultiItemHeldCartRestoresAllItemsOnceWithoutNoShowPenalty() {
        ExpiredCandidate expiredHold = new ExpiredCandidate(5L, 50L);
        when(reservationRepository.findExpiredHoldCandidates(any())).thenReturn(List.of(expiredHold));
        when(reservationRepository.findExpiredCandidates(any())).thenReturn(List.of());
        when(reservationRepository.markExpiredIfHeld(eq(5L), any())).thenReturn(1);
        when(reservationItemRepository.findByReservationIdWithListing(5L))
                .thenReturn(List.of(item(5L, 501L, 2), item(5L, 502L, 3)));

        int expired = service.expireOverdueReservations();

        assertThat(expired).isEqualTo(1);
        verify(foodListingRepository).restoreStock(501L, 2);
        verify(foodListingRepository).restoreStock(502L, 3);
        verify(userRepository, never()).findById(any());
        verify(reservationRepository, never())
                .countByCustomerIdAndStatusAndExpiredReasonAndExpiredAtGreaterThanEqual(any(), any(), any(), any());
        verify(notifier, never()).send(any(), any());
    }

    private ReservationItem item(Long resId, Long listingId, int qty) {
        User owner = new User("owner" + listingId + "@ex.com", "h", null, UserRole.RESTAURANT);
        User cust = new User("cust" + resId + "@ex.com", "h", null, UserRole.CUSTOMER);
        Restaurant r = new Restaurant(owner, "Cafe", "Main Rd");
        Instant deadline = Instant.now().plus(Duration.ofHours(1));
        FoodListing l = new FoodListing(
                r, "Box " + listingId, null, null, new BigDecimal("50.00"), 5,
                deadline.minus(Duration.ofHours(2)), deadline);
        ReflectionTestUtils.setField(l, "id", listingId);
        Reservation res = new Reservation(cust, r, "qr-" + resId, "k-" + resId, PaymentMethod.CASH);
        ReflectionTestUtils.setField(res, "id", resId);
        return new ReservationItem(res, l, qty, new BigDecimal("50.00"));
    }
}
