package com.lastcrumb.android.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.lastcrumb.android.data.model.PickupVerification;
import com.lastcrumb.android.data.repository.ReservationRepository;
import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.Test;

public class RestaurantHomeViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantRule = new InstantTaskExecutorRule();

    @Test
    public void verifyCodeRejectsBlankToken() {
        ReservationRepository repo = mock(ReservationRepository.class);
        RestaurantHomeViewModel vm = new RestaurantHomeViewModel(repo);

        vm.verifyCode("   ");

        RestaurantHomeViewModel.UiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertEquals("Enter a pickup code first.", state.errorMessage);
        assertNull(state.verification);
    }

    @Test
    public void verifyThenConfirmClearsPreviewAndBlocksDoubleTap() {
        ReservationRepository repo = mock(ReservationRepository.class);
        PickupVerification preview = new PickupVerification();
        preview.reservationId = 42L;
        preview.listingTitle = "Veg Thali";
        preview.qty = 2;
        preview.totalAmount = new BigDecimal("120.00");

        doAnswer(inv -> {
            ReservationRepository.VerifyCallback cb = inv.getArgument(1);
            cb.onSuccess(preview);
            return null;
        }).when(repo).verifyPickup(eq("tok-abc"), any());

        AtomicReference<ReservationRepository.ActionCallback> confirmCb = new AtomicReference<>();
        doAnswer(inv -> {
            confirmCb.set(inv.getArgument(1));
            return null;
        }).when(repo).confirmPickup(eq("tok-abc"), any());

        RestaurantHomeViewModel vm = new RestaurantHomeViewModel(repo);
        vm.verifyCode("  tok-abc  ");

        RestaurantHomeViewModel.UiState verified = vm.getUiState().getValue();
        assertNotNull(verified);
        assertSame(preview, verified.verification);
        assertEquals("tok-abc", verified.qrToken);

        vm.confirmCollectedCash();
        vm.confirmCollectedCash();
        verify(repo, times(1)).confirmPickup(eq("tok-abc"), any());
        assertTrue(vm.getUiState().getValue().confirming);

        confirmCb.get().onSuccess();
        RestaurantHomeViewModel.UiState confirmed = vm.getUiState().getValue();
        assertNotNull(confirmed);
        assertFalse(confirmed.confirming);
        assertNull(confirmed.verification);
        assertEquals("Pickup confirmed and marked paid.", confirmed.confirmedMessage);
    }

    @Test
    public void surfacesServerErrorWhenAlreadyConfirmed() {
        ReservationRepository repo = mock(ReservationRepository.class);
        doAnswer(inv -> {
            ReservationRepository.VerifyCallback cb = inv.getArgument(1);
            cb.onError("Reservation is already completed, cancelled, or expired, or not yet placed");
            return null;
        }).when(repo).verifyPickup(eq("tok-used"), any());

        RestaurantHomeViewModel vm = new RestaurantHomeViewModel(repo);
        vm.verifyCode("tok-used");

        RestaurantHomeViewModel.UiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertFalse(state.loading);
        assertNull(state.verification);
        assertTrue(state.errorMessage.contains("already completed"));
    }
}
