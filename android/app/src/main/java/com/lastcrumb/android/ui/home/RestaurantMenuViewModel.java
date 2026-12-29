package com.lastcrumb.android.ui.home;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.lastcrumb.android.data.model.Listing;
import com.lastcrumb.android.data.repository.RestaurantRepository;
import java.util.Collections;
import java.util.List;

public class RestaurantMenuViewModel extends ViewModel {

    public static class UiState {
        public final boolean loading;
        public final List<Listing> items;
        public final String errorMessage;

        public UiState(boolean loading, List<Listing> items, String errorMessage) {
            this.loading = loading;
            this.items = items;
            this.errorMessage = errorMessage;
        }

        public boolean isEmpty() {
            return !loading && errorMessage == null && (items == null || items.isEmpty());
        }
    }

    private final RestaurantRepository restaurantRepository;
    private final MutableLiveData<UiState> uiState =
            new MutableLiveData<>(new UiState(true, Collections.emptyList(), null));

    public RestaurantMenuViewModel(RestaurantRepository restaurantRepository) {
        this.restaurantRepository = restaurantRepository;
    }

    public LiveData<UiState> getUiState() {
        return uiState;
    }

    public void loadMenu(long restaurantId) {
        uiState.setValue(new UiState(true, Collections.emptyList(), null));
        restaurantRepository.loadMenu(restaurantId, new RestaurantRepository.MenuCallback() {
            @Override
            public void onSuccess(List<Listing> items) {
                uiState.postValue(new UiState(false, items, null));
            }

            @Override
            public void onError(String message) {
                uiState.postValue(new UiState(false, Collections.emptyList(), message));
            }
        });
    }
}
