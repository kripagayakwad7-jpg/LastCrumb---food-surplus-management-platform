package com.lastcrumb.android.ui.detail;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.lastcrumb.android.data.model.Reservation;
import com.lastcrumb.android.data.repository.ReservationRepository;
import java.util.UUID;

public class FoodDetailViewModel extends ViewModel {

    public static class UiState {
        public final int qty;
        public final boolean loading;
        public final Reservation createdReservation;
        public final String errorMessage;

        public UiState(int qty, boolean loading, Reservation createdReservation, String errorMessage) {
            this.qty = qty;
            this.loading = loading;
            this.createdReservation = createdReservation;
            this.errorMessage = errorMessage;
        }
    }

    private final ReservationRepository reservationRepository;
    private final long listingId;
    private final int maxQty;
    private final MutableLiveData<UiState> uiState;

    private int currentQty = 1;
    private String idempotencyKey;
    private boolean inFlight = false;

    public FoodDetailViewModel(
            ReservationRepository reservationRepository, long listingId, int maxQty) {
        this.reservationRepository = reservationRepository;
        this.listingId = listingId;
        this.maxQty = Math.max(1, maxQty);
        this.idempotencyKey = generateKey();
        this.uiState = new MutableLiveData<>(new UiState(currentQty, false, null, null));
    }

    public LiveData<UiState> getUiState() {
        return uiState;
    }

    public void incrementQty() {
        if (inFlight || currentQty >= maxQty) {
            return;
        }
        currentQty++;
        idempotencyKey = generateKey();
        uiState.setValue(new UiState(currentQty, false, null, null));
    }

    public void decrementQty() {
        if (inFlight || currentQty <= 1) {
            return;
        }
        currentQty--;
        idempotencyKey = generateKey();
        uiState.setValue(new UiState(currentQty, false, null, null));
    }

    public void reserve() {
        // Ignore duplicate taps while a reservation request is already running.
        if (inFlight) {
            return;
        }
        inFlight = true;
        String keyForAttempt = idempotencyKey;
        uiState.setValue(new UiState(currentQty, true, null, null));

        reservationRepository.createReservation(
                listingId, currentQty, keyForAttempt, new ReservationRepository.ReserveCallback() {
                    @Override
                    public void onSuccess(Reservation reservation) {
                        inFlight = false;
                        uiState.postValue(new UiState(currentQty, false, reservation, null));
                    }

                    @Override
                    public void onError(String message) {
                        // Keep the same idempotencyKey so retrying the same qty after a timeout is safe.
                        inFlight = false;
                        uiState.postValue(new UiState(currentQty, false, null, message));
                    }
                });
    }

    String getCurrentIdempotencyKey() {
        return idempotencyKey;
    }

    protected String generateKey() {
        return UUID.randomUUID().toString();
    }
}
