package com.lastcrumb.android.data.network;

import com.lastcrumb.android.data.model.Listing;
import com.lastcrumb.android.data.model.PageResponse;
import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Query;

public interface ListingApi {

    @GET("api/v1/listings")
    Call<PageResponse<Listing>> browseListings(@Query("page") int page, @Query("size") int size);
}
