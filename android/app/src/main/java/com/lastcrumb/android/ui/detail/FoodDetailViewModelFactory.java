package com.lastcrumb.android.ui.detail;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.lastcrumb.android.data.repository.ReservationRepository;

public class FoodDetailViewModelFactory implements ViewModelProvider.Factory {

    private final ReservationRepository reservationRepository;
    private final long listingId;
    private final int maxQty;

    public FoodDetailViewModelFactory(
            ReservationRepository reservationRepository, long listingId, int maxQty) {
        this.reservationRepository = reservationRepository;
        this.listingId = listingId;
        this.maxQty = maxQty;
    }

    @NonNull
    @Override
    @SuppressWarnings("unchecked")
    public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
        if (modelClass.isAssignableFrom(FoodDetailViewModel.class)) {
            return (T) new FoodDetailViewModel(reservationRepository, listingId, maxQty);
        }
        throw new IllegalArgumentException("Unknown ViewModel class: " + modelClass.getName());
    }
}
