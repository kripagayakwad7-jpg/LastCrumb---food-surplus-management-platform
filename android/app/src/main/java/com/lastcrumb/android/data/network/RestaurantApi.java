package com.lastcrumb.android.data.network;

import com.lastcrumb.android.data.model.Listing;
import com.lastcrumb.android.data.model.RestaurantBrowseItem;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Path;

public interface RestaurantApi {

    @GET("api/v1/restaurants/browse")
    Call<List<RestaurantBrowseItem>> browseRestaurants();

    @GET("api/v1/restaurants/{id}/listings")
    Call<List<Listing>> getRestaurantListings(@Path("id") long restaurantId);
}
