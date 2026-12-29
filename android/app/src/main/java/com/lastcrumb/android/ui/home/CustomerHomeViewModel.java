package com.lastcrumb.android.ui.home;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.lastcrumb.android.data.model.RestaurantBrowseItem;
import com.lastcrumb.android.data.repository.RestaurantRepository;
import java.util.Collections;
import java.util.List;

public class CustomerHomeViewModel extends ViewModel {

    public static class UiState {
        public final boolean loading;
        public final List<RestaurantBrowseItem> restaurants;
        public final String errorMessage;

        public UiState(boolean loading, List<RestaurantBrowseItem> restaurants, String errorMessage) {
            this.loading = loading;
            this.restaurants = restaurants;
            this.errorMessage = errorMessage;
        }

        public boolean isEmpty() {
            return !loading && errorMessage == null && (restaurants == null || restaurants.isEmpty());
        }
    }

    private final RestaurantRepository restaurantRepository;
    private final MutableLiveData<UiState> uiState =
            new MutableLiveData<>(new UiState(true, Collections.emptyList(), null));

    public CustomerHomeViewModel(RestaurantRepository restaurantRepository) {
        this.restaurantRepository = restaurantRepository;
    }

    public LiveData<UiState> getUiState() {
        return uiState;
    }

    public void loadRestaurants() {
        uiState.setValue(new UiState(true, Collections.emptyList(), null));
        restaurantRepository.browseRestaurants(new RestaurantRepository.RestaurantsCallback() {
            @Override
            public void onSuccess(List<RestaurantBrowseItem> restaurants) {
                uiState.postValue(new UiState(false, restaurants, null));
            }

            @Override
            public void onError(String message) {
                uiState.postValue(new UiState(false, Collections.emptyList(), message));
            }
        });
    }
}
