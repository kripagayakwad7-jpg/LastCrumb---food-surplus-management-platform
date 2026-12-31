package com.lastcrumb.android.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.gson.Gson;
import com.lastcrumb.android.data.model.ApiError;
import com.lastcrumb.android.data.model.ConfirmPickupRequest;
import com.lastcrumb.android.data.model.CreateReservationRequest;
import com.lastcrumb.android.data.model.PickupVerification;
import com.lastcrumb.android.data.model.Reservation;
import com.lastcrumb.android.data.network.ReservationApi;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ReservationRepository {

    public interface ReserveCallback {
        void onSuccess(Reservation reservation);

        void onError(String message);
    }

    public interface OptionalCartCallback {
        void onLoaded(@Nullable Reservation activeCart);

        void onError(String message);
    }

    public interface ListCallback {
        void onSuccess(List<Reservation> reservations);

        void onError(String message);
    }

    public interface VerifyCallback {
        void onSuccess(PickupVerification verification);

        void onError(String message);
    }

    public interface ActionCallback {
        void onSuccess();

        void onError(String message);
    }

    private final ReservationApi reservationApi;
    private final Gson gson = new Gson();

    public ReservationRepository(ReservationApi reservationApi) {
        this.reservationApi = reservationApi;
    }

    public void createReservation(long listingId, int qty, String idempotencyKey, ReserveCallback callback) {
        CreateReservationRequest request = new CreateReservationRequest(listingId, qty, idempotencyKey);
        reservationApi.addCartItem(request).enqueue(new Callback<>() {
            @Override
            public void onResponse(
                    @NonNull Call<Reservation> call,
                    @NonNull Response<Reservation> response) {
                if (response.isSuccessful() && response.body() != null) {
                    callback.onSuccess(response.body());
                    return;
                }
                callback.onError(parseError(response, "Could not add item to cart"));
            }

            @Override
            public void onFailure(@NonNull Call<Reservation> call, @NonNull Throwable t) {
                callback.onError("Cannot reach server. Tap Add to cart again to retry safely.");
            }
        });
    }

    public void loadActiveCart(OptionalCartCallback callback) {
        reservationApi.getActiveCart().enqueue(new Callback<>() {
            @Override
            public void onResponse(
                    @NonNull Call<Reservation> call,
                    @NonNull Response<Reservation> response) {
                if (response.code() == 204) {
                    callback.onLoaded(null);
                    return;
                }
                if (response.isSuccessful()) {
                    callback.onLoaded(response.body());
                    return;
                }
                callback.onError(parseError(response, "Could not load cart"));
            }

            @Override
            public void onFailure(@NonNull Call<Reservation> call, @NonNull Throwable t) {
                callback.onError("Cannot reach server.");
            }
        });
    }

    public void placeActiveCart(ReserveCallback callback) {
        reservationApi.placeCart().enqueue(new Callback<>() {
            @Override
            public void onResponse(
                    @NonNull Call<Reservation> call,
                    @NonNull Response<Reservation> response) {
                if (response.isSuccessful() && response.body() != null) {
                    callback.onSuccess(response.body());
                    return;
                }
                callback.onError(parseError(response, "Could not place order"));
            }

            @Override
            public void onFailure(@NonNull Call<Reservation> call, @NonNull Throwable t) {
                callback.onError("Cannot reach server. Check your connection and try again.");
            }
        });
    }

    public void placeOrder(long reservationId, ReserveCallback callback) {
        reservationApi.placeOrder(reservationId).enqueue(new Callback<>() {
            @Override
            public void onResponse(
                    @NonNull Call<Reservation> call,
                    @NonNull Response<Reservation> response) {
                if (response.isSuccessful() && response.body() != null) {
                    callback.onSuccess(response.body());
                    return;
                }
                callback.onError(parseError(response, "Could not place order"));
            }

            @Override
            public void onFailure(@NonNull Call<Reservation> call, @NonNull Throwable t) {
                callback.onError("Cannot reach server. Check your connection and try again.");
            }
        });
    }

    public void loadMyReservations(ListCallback callback) {
        reservationApi.getMyReservations().enqueue(new Callback<>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<Reservation>> call,
                    @NonNull Response<List<Reservation>> response) {
                if (response.isSuccessful()) {
                    List<Reservation> items = response.body() == null
                            ? Collections.emptyList()
                            : response.body();
                    callback.onSuccess(items);
                    return;
                }
                callback.onError(parseError(response, "Could not load your orders"));
            }

            @Override
            public void onFailure(@NonNull Call<List<Reservation>> call, @NonNull Throwable t) {
                callback.onError("Cannot reach server. Check your connection and try again.");
            }
        });
    }

    public void cancelReservation(long reservationId, ActionCallback callback) {
        reservationApi.cancelReservation(reservationId).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<Void> call, @NonNull Response<Void> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess();
                    return;
                }
                callback.onError(parseError(response, "Could not cancel reservation"));
            }

            @Override
            public void onFailure(@NonNull Call<Void> call, @NonNull Throwable t) {
                callback.onError("Cannot reach server. Check your connection and try again.");
            }
        });
    }

    public void verifyPickup(String qrToken, VerifyCallback callback) {
        reservationApi.verifyPickup(new ConfirmPickupRequest(qrToken)).enqueue(new Callback<>() {
            @Override
            public void onResponse(
                    @NonNull Call<PickupVerification> call,
                    @NonNull Response<PickupVerification> response) {
                if (response.isSuccessful() && response.body() != null) {
                    callback.onSuccess(response.body());
                    return;
                }
                callback.onError(parseError(response, "Could not verify pickup code"));
            }

            @Override
            public void onFailure(@NonNull Call<PickupVerification> call, @NonNull Throwable t) {
                callback.onError("Cannot reach server. Check your connection and try again.");
            }
        });
    }

    public void confirmPickup(String qrToken, ActionCallback callback) {
        reservationApi.confirmPickup(new ConfirmPickupRequest(qrToken)).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<Void> call, @NonNull Response<Void> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess();
                    return;
                }
                callback.onError(parseError(response, "Could not confirm pickup"));
            }

            @Override
            public void onFailure(@NonNull Call<Void> call, @NonNull Throwable t) {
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
