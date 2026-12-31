package com.lastcrumb.android.ui.order;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.lastcrumb.android.data.model.Reservation;
import com.lastcrumb.android.data.model.ReservationStatus;
import com.lastcrumb.android.data.repository.ReservationRepository;
import java.util.List;

public class MyOrderViewModel extends ViewModel {

    public static class UiState {
        public final boolean loading;
        public final boolean busyAction;
        public final Reservation reservation;
        public final String loadError;
        public final String actionError;

        public UiState(
                boolean loading,
                boolean busyAction,
                Reservation reservation,
                String loadError,
                String actionError) {
            this.loading = loading;
            this.busyAction = busyAction;
            this.reservation = reservation;
            this.loadError = loadError;
            this.actionError = actionError;
        }

        public boolean isEmpty() {
            return !loading && loadError == null && reservation == null;
        }
    }

    private final ReservationRepository reservationRepository;
    private final MutableLiveData<UiState> uiState =
            new MutableLiveData<>(new UiState(true, false, null, null, null));

    public MyOrderViewModel(ReservationRepository reservationRepository) {
        this.reservationRepository = reservationRepository;
    }

    public LiveData<UiState> getUiState() {
        return uiState;
    }

    public void loadLatestOrder() {
        uiState.setValue(new UiState(true, false, null, null, null));
        reservationRepository.loadMyReservations(new ReservationRepository.ListCallback() {
            @Override
            public void onSuccess(List<Reservation> reservations) {
                Reservation chosen = pickOrderToShow(reservations);
                uiState.postValue(new UiState(false, false, chosen, null, null));
            }

            @Override
            public void onError(String message) {
                uiState.postValue(new UiState(false, false, null, message, null));
            }
        });
    }

    public void placeCurrentOrder() {
        UiState current = uiState.getValue();
        if (current == null || current.busyAction || current.reservation == null
                || current.reservation.status != ReservationStatus.HELD) {
            return;
        }
        Reservation target = current.reservation;
        uiState.setValue(new UiState(false, true, target, null, null));

        reservationRepository.placeActiveCart(new ReservationRepository.ReserveCallback() {
            @Override
            public void onSuccess(Reservation placed) {
                uiState.postValue(new UiState(false, false, placed, null, null));
            }

            @Override
            public void onError(String message) {
                // Refresh from server so an expired hold switches cleanly to EXPIRED.
                reservationRepository.loadMyReservations(new ReservationRepository.ListCallback() {
                    @Override
                    public void onSuccess(List<Reservation> reservations) {
                        uiState.postValue(new UiState(false, false, pickOrderToShow(reservations), null, message));
                    }

                    @Override
                    public void onError(String ignored) {
                        uiState.postValue(new UiState(false, false, target, null, message));
                    }
                });
            }
        });
    }

    public void cancelCurrentOrder() {
        UiState current = uiState.getValue();
        if (current == null || current.busyAction || current.reservation == null
                || (current.reservation.status != ReservationStatus.HELD
                        && current.reservation.status != ReservationStatus.RESERVED)) {
            return;
        }
        Reservation target = current.reservation;
        uiState.setValue(new UiState(false, true, target, null, null));

        reservationRepository.cancelReservation(target.id, new ReservationRepository.ActionCallback() {
            @Override
            public void onSuccess() {
                loadLatestOrder();
            }

            @Override
            public void onError(String message) {
                uiState.postValue(new UiState(false, false, target, null, message));
            }
        });
    }

    private Reservation pickOrderToShow(List<Reservation> reservations) {
        if (reservations == null || reservations.isEmpty()) {
            return null;
        }
        for (Reservation r : reservations) {
            if (r.status == ReservationStatus.HELD || r.status == ReservationStatus.RESERVED) {
                return r;
            }
        }
        return reservations.get(0);
    }
}
