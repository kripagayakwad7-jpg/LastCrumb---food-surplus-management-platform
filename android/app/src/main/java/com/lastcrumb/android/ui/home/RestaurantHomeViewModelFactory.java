package com.lastcrumb.android.ui.home;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.lastcrumb.android.data.repository.ReservationRepository;

public class RestaurantHomeViewModelFactory implements ViewModelProvider.Factory {

    private final ReservationRepository reservationRepository;

    public RestaurantHomeViewModelFactory(ReservationRepository reservationRepository) {
        this.reservationRepository = reservationRepository;
    }

    @NonNull
    @Override
    @SuppressWarnings("unchecked")
    public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
        if (modelClass.isAssignableFrom(RestaurantHomeViewModel.class)) {
            return (T) new RestaurantHomeViewModel(reservationRepository);
        }
        throw new IllegalArgumentException("Unknown ViewModel class: " + modelClass.getName());
    }
}
