package com.lastcrumb.android.ui.home;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.lastcrumb.android.data.repository.ListingRepository;

public class CustomerHomeViewModelFactory implements ViewModelProvider.Factory {

    private final ListingRepository listingRepository;

    public CustomerHomeViewModelFactory(ListingRepository listingRepository) {
        this.listingRepository = listingRepository;
    }

    @NonNull
    @Override
    @SuppressWarnings("unchecked")
    public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
        if (modelClass.isAssignableFrom(CustomerHomeViewModel.class)) {
            return (T) new CustomerHomeViewModel(listingRepository);
        }
        throw new IllegalArgumentException("Unknown ViewModel class: " + modelClass.getName());
    }
}
