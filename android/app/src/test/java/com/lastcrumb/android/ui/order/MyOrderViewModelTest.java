package com.lastcrumb.android.ui.order;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.lastcrumb.android.data.model.Reservation;
import com.lastcrumb.android.data.model.ReservationStatus;
import com.lastcrumb.android.data.repository.ReservationRepository;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Rule;
import org.junit.Test;

public class MyOrderViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantRule = new InstantTaskExecutorRule();

    @Test
    public void prefersActiveReservedOrderOverRecentFinalOrders() {
        ReservationRepository repo = mock(ReservationRepository.class);
        Reservation completed = new Reservation();
        completed.id = 1L;
        completed.status = ReservationStatus.COMPLETED;
        Reservation active = new Reservation();
        active.id = 2L;
        active.status = ReservationStatus.RESERVED;

        doAnswer(inv -> {
            ReservationRepository.ListCallback cb = inv.getArgument(0);
            cb.onSuccess(List.of(completed, active));
            return null;
        }).when(repo).loadMyReservations(any());

        MyOrderViewModel vm = new MyOrderViewModel(repo);
        vm.loadLatestOrder();

        MyOrderViewModel.UiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertFalse(state.loading);
        assertSame(active, state.reservation);
    }

    @Test
    public void emitsEmptyAndErrorStates() {
        ReservationRepository repo = mock(ReservationRepository.class);
        doAnswer(inv -> {
            ReservationRepository.ListCallback cb = inv.getArgument(0);
            cb.onSuccess(Collections.emptyList());
            return null;
        }).when(repo).loadMyReservations(any());

        MyOrderViewModel vm = new MyOrderViewModel(repo);
        vm.loadLatestOrder();
        assertTrue(vm.getUiState().getValue().isEmpty());

        doAnswer(inv -> {
            ReservationRepository.ListCallback cb = inv.getArgument(0);
            cb.onError("Network error");
            return null;
        }).when(repo).loadMyReservations(any());

        vm.loadLatestOrder();
        MyOrderViewModel.UiState errorState = vm.getUiState().getValue();
        assertNotNull(errorState);
        assertFalse(errorState.loading);
        assertEquals("Network error", errorState.loadError);
        assertFalse(errorState.isEmpty());
    }

    @Test
    public void cancelRefreshesOrderAndIgnoresNonReservedOrder() {
        ReservationRepository repo = mock(ReservationRepository.class);
        Reservation active = new Reservation();
        active.id = 9L;
        active.status = ReservationStatus.RESERVED;
        Reservation cancelled = new Reservation();
        cancelled.id = 9L;
        cancelled.status = ReservationStatus.CANCELLED;

        AtomicInteger loadCount = new AtomicInteger(0);
        doAnswer(inv -> {
            ReservationRepository.ListCallback cb = inv.getArgument(0);
            cb.onSuccess(List.of(loadCount.getAndIncrement() == 0 ? active : cancelled));
            return null;
        }).when(repo).loadMyReservations(any());

        doAnswer(inv -> {
            ReservationRepository.ActionCallback cb = inv.getArgument(1);
            cb.onSuccess();
            return null;
        }).when(repo).cancelReservation(eq(9L), any());

        MyOrderViewModel vm = new MyOrderViewModel(repo);
        vm.loadLatestOrder();
        assertEquals(ReservationStatus.RESERVED, vm.getUiState().getValue().reservation.status);

        vm.cancelCurrentOrder();
        assertEquals(2, loadCount.get());
        assertEquals(ReservationStatus.CANCELLED, vm.getUiState().getValue().reservation.status);
        assertFalse(vm.getUiState().getValue().cancelling);

        // Calling cancel again on CANCELLED should be ignored.
        vm.cancelCurrentOrder();
        verify(repo, never()).cancelReservation(eq(10L), any());
        verify(repo).cancelReservation(eq(9L), any());
    }
}
