package com.lastcrumb.android.ui.home;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.lastcrumb.android.data.model.Listing;
import com.lastcrumb.android.data.repository.ListingRepository;
import java.util.Collections;
import java.util.List;

public class CustomerHomeViewModel extends ViewModel {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 20;

    public static class UiState {
        public final boolean loading;
        public final List<Listing> listings;
        public final String errorMessage;

        public UiState(boolean loading, List<Listing> listings, String errorMessage) {
            this.loading = loading;
            this.listings = listings;
            this.errorMessage = errorMessage;
        }

        public boolean isEmpty() {
            return !loading && errorMessage == null && (listings == null || listings.isEmpty());
        }
    }

    private final ListingRepository listingRepository;
    private final MutableLiveData<UiState> uiState =
            new MutableLiveData<>(new UiState(true, Collections.emptyList(), null));

    public CustomerHomeViewModel(ListingRepository listingRepository) {
        this.listingRepository = listingRepository;
    }

    public LiveData<UiState> getUiState() {
        return uiState;
    }

    public void loadListings() {
        uiState.setValue(new UiState(true, Collections.emptyList(), null));
        listingRepository.loadListings(DEFAULT_PAGE, DEFAULT_SIZE, new ListingRepository.ListingsCallback() {
            @Override
            public void onSuccess(List<Listing> listings) {
                uiState.postValue(new UiState(false, listings, null));
            }

            @Override
            public void onError(String message) {
                uiState.postValue(new UiState(false, Collections.emptyList(), message));
            }
        });
    }
}
