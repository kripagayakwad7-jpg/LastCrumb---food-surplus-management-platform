package com.lastcrumb.android.data.repository;

import androidx.annotation.NonNull;
import com.google.gson.Gson;
import com.lastcrumb.android.data.model.ApiError;
import com.lastcrumb.android.data.model.Listing;
import com.lastcrumb.android.data.model.PageResponse;
import com.lastcrumb.android.data.network.ListingApi;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ListingRepository {

    public interface ListingsCallback {
        void onSuccess(List<Listing> listings);

        void onError(String message);
    }

    private final ListingApi listingApi;
    private final Gson gson = new Gson();

    public ListingRepository(ListingApi listingApi) {
        this.listingApi = listingApi;
    }

    public void loadListings(int page, int size, ListingsCallback callback) {
        listingApi.browseListings(page, size).enqueue(new Callback<>() {
            @Override
            public void onResponse(
                    @NonNull Call<PageResponse<Listing>> call,
                    @NonNull Response<PageResponse<Listing>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    List<Listing> items = response.body().content == null
                            ? Collections.emptyList()
                            : response.body().content;
                    callback.onSuccess(items);
                    return;
                }
                callback.onError(parseErrorMessage(response));
            }

            @Override
            public void onFailure(@NonNull Call<PageResponse<Listing>> call, @NonNull Throwable t) {
                callback.onError("Cannot reach server. Check your connection and try again.");
            }
        });
    }

    private String parseErrorMessage(Response<PageResponse<Listing>> response) {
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
        return "Could not load listings (HTTP " + response.code() + ")";
    }
}
