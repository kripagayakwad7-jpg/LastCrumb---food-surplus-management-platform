package com.lastcrumb.android.ui.detail;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.lastcrumb.android.data.model.Reservation;
import com.lastcrumb.android.data.model.ReservationStatus;
import com.lastcrumb.android.data.repository.ReservationRepository;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.Test;

public class FoodDetailViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantRule = new InstantTaskExecutorRule();

    @Test
    public void clampsQtyBetweenOneAndMaxQty() {
        ReservationRepository repo = mock(ReservationRepository.class);
        FoodDetailViewModel vm = new FoodDetailViewModel(repo, 10L, 3);

        assertEquals(1, vm.getUiState().getValue().qty);

        vm.decrementQty();
        assertEquals(1, vm.getUiState().getValue().qty);

        vm.incrementQty();
        vm.incrementQty();
        assertEquals(3, vm.getUiState().getValue().qty);

        vm.incrementQty();
        assertEquals(3, vm.getUiState().getValue().qty);
    }

    @Test
    public void ignoresDuplicateTapWhileRequestIsInFlight() {
        ReservationRepository repo = mock(ReservationRepository.class);
        AtomicReference<ReservationRepository.ReserveCallback> captured = new AtomicReference<>();

        doAnswer(inv -> {
            captured.set(inv.getArgument(3));
            return null;
        }).when(repo).createReservation(anyLong(), anyInt(), any(), any());

        FoodDetailViewModel vm = new FoodDetailViewModel(repo, 5L, 4);
        vm.reserve();
        vm.reserve();

        verify(repo, times(1)).createReservation(eq(5L), eq(1), any(), any());
        assertTrue(vm.getUiState().getValue().loading);

        Reservation created = new Reservation();
        created.id = 42L;
        created.status = ReservationStatus.RESERVED;
        captured.get().onSuccess(created);

        FoodDetailViewModel.UiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertFalse(state.loading);
        assertSame(created, state.createdReservation);
    }

    @Test
    public void reusesSameIdempotencyKeyOnRetryAfterErrorAndChangesOnQtyChange() {
        ReservationRepository repo = mock(ReservationRepository.class);
        AtomicInteger keyCounter = new AtomicInteger(0);
        AtomicReference<String> firstKey = new AtomicReference<>();
        AtomicReference<String> retryKey = new AtomicReference<>();

        doAnswer(inv -> {
            String key = inv.getArgument(2);
            ReservationRepository.ReserveCallback cb = inv.getArgument(3);
            if (firstKey.get() == null) {
                firstKey.set(key);
            } else {
                retryKey.set(key);
            }
            cb.onError("You already have an active reservation");
            return null;
        }).when(repo).createReservation(anyLong(), anyInt(), any(), any());

        FoodDetailViewModel vm = new FoodDetailViewModel(repo, 5L, 4) {
            @Override
            protected String generateKey() {
                return "key-" + keyCounter.incrementAndGet();
            }
        };

        vm.reserve();
        assertEquals("You already have an active reservation", vm.getUiState().getValue().errorMessage);
        assertFalse(vm.getUiState().getValue().loading);

        vm.reserve();
        assertEquals(firstKey.get(), retryKey.get());

        vm.incrementQty();
        assertNotEquals(firstKey.get(), vm.getCurrentIdempotencyKey());
    }
}
