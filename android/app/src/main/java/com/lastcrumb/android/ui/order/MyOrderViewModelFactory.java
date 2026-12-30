package com.lastcrumb.android.ui.order;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.lastcrumb.android.data.repository.ReservationRepository;

public class MyOrderViewModelFactory implements ViewModelProvider.Factory {

    private final ReservationRepository reservationRepository;

    public MyOrderViewModelFactory(ReservationRepository reservationRepository) {
        this.reservationRepository = reservationRepository;
    }

    @NonNull
    @Override
    @SuppressWarnings("unchecked")
    public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
        if (modelClass.isAssignableFrom(MyOrderViewModel.class)) {
            return (T) new MyOrderViewModel(reservationRepository);
        }
        throw new IllegalArgumentException("Unknown ViewModel class: " + modelClass.getName());
    }
}
