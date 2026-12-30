package com.lastcrumb.android.data.network;

import com.lastcrumb.android.BuildConfig;
import com.lastcrumb.android.data.session.SessionManager;
import com.lastcrumb.android.data.storage.TokenStorage;
import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class ApiClient {

    private ApiClient() {
    }

    public static AuthApi createAuthApi(TokenStorage tokenStorage) {
        return createRetrofit(tokenStorage).create(AuthApi.class);
    }

    public static ListingApi createListingApi(TokenStorage tokenStorage) {
        return createRetrofit(tokenStorage).create(ListingApi.class);
    }

    public static RestaurantApi createRestaurantApi(TokenStorage tokenStorage) {
        return createRetrofit(tokenStorage).create(RestaurantApi.class);
    }

    public static ReservationApi createReservationApi(TokenStorage tokenStorage) {
        return createRetrofit(tokenStorage).create(ReservationApi.class);
    }

    private static Retrofit createRetrofit(TokenStorage tokenStorage) {
        OkHttpClient.Builder clientBuilder = new OkHttpClient.Builder()
                .addInterceptor(new AuthInterceptor(tokenStorage))
                .addInterceptor(new SessionExpirationInterceptor(
                        tokenStorage, () -> SessionManager.getInstance().notifySessionExpired()));

        if (BuildConfig.DEBUG) {
            HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
            logging.redactHeader("Authorization");
            logging.setLevel(HttpLoggingInterceptor.Level.BASIC);
            clientBuilder.addInterceptor(logging);
        }

        return new Retrofit.Builder()
                .baseUrl(BuildConfig.BASE_URL)
                .client(clientBuilder.build())
                .addConverterFactory(GsonConverterFactory.create())
                .build();
    }
}
