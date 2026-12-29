package com.lastcrumb.android.ui.home;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.lastcrumb.android.data.repository.RestaurantRepository;

public class RestaurantMenuViewModelFactory implements ViewModelProvider.Factory {

    private final RestaurantRepository restaurantRepository;

    public RestaurantMenuViewModelFactory(RestaurantRepository restaurantRepository) {
        this.restaurantRepository = restaurantRepository;
    }

    @NonNull
    @Override
    @SuppressWarnings("unchecked")
    public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
        if (modelClass.isAssignableFrom(RestaurantMenuViewModel.class)) {
            return (T) new RestaurantMenuViewModel(restaurantRepository);
        }
        throw new IllegalArgumentException("Unknown ViewModel class: " + modelClass.getName());
    }
}
