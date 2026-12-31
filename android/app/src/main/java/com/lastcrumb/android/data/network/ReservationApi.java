package com.lastcrumb.android.data.network;

import com.lastcrumb.android.data.model.ConfirmPickupRequest;
import com.lastcrumb.android.data.model.CreateReservationRequest;
import com.lastcrumb.android.data.model.PickupVerification;
import com.lastcrumb.android.data.model.Reservation;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Path;

public interface ReservationApi {

    @POST("api/v1/cart/items")
    Call<Reservation> addCartItem(@Body CreateReservationRequest request);

    @GET("api/v1/cart")
    Call<Reservation> getActiveCart();

    @POST("api/v1/cart/place")
    Call<Reservation> placeCart();

    @POST("api/v1/reservations")
    Call<Reservation> createReservation(@Body CreateReservationRequest request);

    @POST("api/v1/reservations/{id}/place")
    Call<Reservation> placeOrder(@Path("id") long reservationId);

    @GET("api/v1/reservations/mine")
    Call<List<Reservation>> getMyReservations();

    @POST("api/v1/reservations/{id}/cancel")
    Call<Void> cancelReservation(@Path("id") long reservationId);

    @POST("api/v1/reservations/verify-pickup")
    Call<PickupVerification> verifyPickup(@Body ConfirmPickupRequest request);

    @POST("api/v1/reservations/confirm-pickup")
    Call<Void> confirmPickup(@Body ConfirmPickupRequest request);
}
