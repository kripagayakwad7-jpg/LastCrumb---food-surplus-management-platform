package com.lastcrumb.reservation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.notification.Notifier;
import com.lastcrumb.listing.repository.FoodListingRepository;
import com.lastcrumb.reservation.entity.ReservationStatus;
import com.lastcrumb.reservation.repository.ReservationRepository;
import com.lastcrumb.reservation.repository.ReservationRepository.ExpiredCandidate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class ReservationExpiryServiceTest {

    @Mock
    private ReservationRepository reservationRepository;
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
        ExpiredCandidate failing = new ExpiredCandidate(1L, 10L, 100L, 1);
        ExpiredCandidate succeeding = new ExpiredCandidate(2L, 20L, 200L, 2);
        when(reservationRepository.findExpiredCandidates(any())).thenReturn(List.of(failing, succeeding));
        when(reservationRepository.markExpiredIfReserved(eq(1L), any()))
                .thenThrow(new RuntimeException("simulated db error"));
        when(reservationRepository.markExpiredIfReserved(eq(2L), any())).thenReturn(1);
        when(reservationRepository.countByCustomerIdAndStatusAndExpiredAtGreaterThanEqual(
                eq(20L), eq(ReservationStatus.EXPIRED), any())).thenReturn(1L);

        int expired = service.expireOverdueReservations();

        assertThat(expired).isEqualTo(1);
        verify(foodListingRepository).restoreStock(200L, 2);
        verify(notifier).send(eq(20L), any());
    }

    @Test
    void appliesSevenDayBlockAfterThreeMissesInThirtyDays() {
        ExpiredCandidate thirdMiss = new ExpiredCandidate(3L, 30L, 300L, 1);
        User customer = new User("miss@example.com", "hashed", null, UserRole.CUSTOMER);
        when(reservationRepository.findExpiredCandidates(any())).thenReturn(List.of(thirdMiss));
        when(reservationRepository.markExpiredIfReserved(eq(3L), any())).thenReturn(1);
        when(reservationRepository.countByCustomerIdAndStatusAndExpiredAtGreaterThanEqual(
                eq(30L), eq(ReservationStatus.EXPIRED), any())).thenReturn(3L);
        when(userRepository.findById(30L)).thenReturn(Optional.of(customer));

        int expired = service.expireOverdueReservations();

        assertThat(expired).isEqualTo(1);
        assertThat(customer.getBlockedUntil()).isNotNull();
        verify(notifier).send(eq(30L), eq(
                "Your reservation expired. Because you missed 3 pickups in 30 days, "
                        + "new reservations are paused for 7 days."));
    }
}
