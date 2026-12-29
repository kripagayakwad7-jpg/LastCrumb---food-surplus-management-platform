package com.lastcrumb.android.data.repository;

import androidx.annotation.NonNull;
import com.google.gson.Gson;
import com.lastcrumb.android.data.model.ApiError;
import com.lastcrumb.android.data.model.Listing;
import com.lastcrumb.android.data.model.RestaurantBrowseItem;
import com.lastcrumb.android.data.network.RestaurantApi;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class RestaurantRepository {

    public interface RestaurantsCallback {
        void onSuccess(List<RestaurantBrowseItem> restaurants);

        void onError(String message);
    }

    public interface MenuCallback {
        void onSuccess(List<Listing> items);

        void onError(String message);
    }

    private final RestaurantApi restaurantApi;
    private final Gson gson = new Gson();

    public RestaurantRepository(RestaurantApi restaurantApi) {
        this.restaurantApi = restaurantApi;
    }

    public void browseRestaurants(RestaurantsCallback callback) {
        restaurantApi.browseRestaurants().enqueue(new Callback<>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<RestaurantBrowseItem>> call,
                    @NonNull Response<List<RestaurantBrowseItem>> response) {
                if (response.isSuccessful()) {
                    List<RestaurantBrowseItem> items = response.body() == null
                            ? Collections.emptyList()
                            : response.body();
                    callback.onSuccess(items);
                    return;
                }
                callback.onError(parseError(response, "Could not load restaurants"));
            }

            @Override
            public void onFailure(@NonNull Call<List<RestaurantBrowseItem>> call, @NonNull Throwable t) {
                callback.onError("Cannot reach server. Check your connection and try again.");
            }
        });
    }

    public void loadMenu(long restaurantId, MenuCallback callback) {
        restaurantApi.getRestaurantListings(restaurantId).enqueue(new Callback<>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<Listing>> call,
                    @NonNull Response<List<Listing>> response) {
                if (response.isSuccessful()) {
                    List<Listing> items = response.body() == null
                            ? Collections.emptyList()
                            : response.body();
                    callback.onSuccess(items);
                    return;
                }
                callback.onError(parseError(response, "Could not load menu"));
            }

            @Override
            public void onFailure(@NonNull Call<List<Listing>> call, @NonNull Throwable t) {
                callback.onError("Cannot reach server. Check your connection and try again.");
            }
        });
    }

    private String parseError(Response<?> response, String fallback) {
        if (response.errorBody() != null) {
            try {
                ApiError error = gson.fromJson(response.errorBody().string(), ApiError.class);
                if (error != null && error.message != null && !error.message.isBlank()) {
                    return error.message;
                }
            } catch (IOException | RuntimeException ignored) {
                // Fall back to generic message below.
            }
        }
        return fallback + " (HTTP " + response.code() + ")";
    }
}
