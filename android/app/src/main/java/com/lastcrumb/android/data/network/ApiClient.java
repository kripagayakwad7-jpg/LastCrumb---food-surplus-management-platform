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

        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(BuildConfig.BASE_URL)
                .client(clientBuilder.build())
                .addConverterFactory(GsonConverterFactory.create())
                .build();

        return retrofit.create(AuthApi.class);
    }
}
