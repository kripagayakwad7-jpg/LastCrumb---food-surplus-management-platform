package com.lastcrumb.android.ui.home;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.lastcrumb.android.data.model.PickupVerification;
import com.lastcrumb.android.data.repository.ReservationRepository;

public class RestaurantHomeViewModel extends ViewModel {

    public static class UiState {
        public final boolean loading;
        public final boolean confirming;
        public final String qrToken;
        public final PickupVerification verification;
        public final String confirmedMessage;
        public final String errorMessage;

        public UiState(
                boolean loading,
                boolean confirming,
                String qrToken,
                PickupVerification verification,
                String confirmedMessage,
                String errorMessage) {
            this.loading = loading;
            this.confirming = confirming;
            this.qrToken = qrToken;
            this.verification = verification;
            this.confirmedMessage = confirmedMessage;
            this.errorMessage = errorMessage;
        }
    }

    private final ReservationRepository reservationRepository;
    private final MutableLiveData<UiState> uiState =
            new MutableLiveData<>(new UiState(false, false, null, null, null, null));

    public RestaurantHomeViewModel(ReservationRepository reservationRepository) {
        this.reservationRepository = reservationRepository;
    }

    public LiveData<UiState> getUiState() {
        return uiState;
    }

    public void verifyCode(String rawToken) {
        String token = rawToken == null ? "" : rawToken.trim();
        if (token.isEmpty()) {
            uiState.setValue(new UiState(false, false, null, null, null, "Enter a pickup code first."));
            return;
        }
        UiState current = uiState.getValue();
        if (current != null && (current.loading || current.confirming)) {
            return;
        }
        uiState.setValue(new UiState(true, false, token, null, null, null));

        reservationRepository.verifyPickup(token, new ReservationRepository.VerifyCallback() {
            @Override
            public void onSuccess(PickupVerification verification) {
                uiState.postValue(new UiState(false, false, token, verification, null, null));
            }

            @Override
            public void onError(String message) {
                uiState.postValue(new UiState(false, false, null, null, null, message));
            }
        });
    }

    public void confirmCollectedCash() {
        UiState current = uiState.getValue();
        if (current == null || current.loading || current.confirming
                || current.verification == null || current.qrToken == null) {
            return;
        }
        String token = current.qrToken;
        PickupVerification preview = current.verification;
        uiState.setValue(new UiState(false, true, token, preview, null, null));

        reservationRepository.confirmPickup(token, new ReservationRepository.ActionCallback() {
            @Override
            public void onSuccess() {
                uiState.postValue(new UiState(
                        false,
                        false,
                        null,
                        null,
                        "Pickup confirmed and marked paid.",
                        null));
            }

            @Override
            public void onError(String message) {
                uiState.postValue(new UiState(false, false, token, preview, null, message));
            }
        });
    }
}
