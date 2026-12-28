package com.lastcrumb.android.data.network;

import androidx.annotation.NonNull;
import com.lastcrumb.android.data.storage.TokenStorage;
import java.io.IOException;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

public class AuthInterceptor implements Interceptor {

    private final TokenStorage tokenStorage;

    public AuthInterceptor(TokenStorage tokenStorage) {
        this.tokenStorage = tokenStorage;
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request original = chain.request();
        String path = original.url().encodedPath();
        if (path.endsWith("/api/v1/auth/login") || path.endsWith("/api/v1/auth/register")) {
            return chain.proceed(original);
        }

        String token = tokenStorage.getAccessToken();
        if (token == null || token.isBlank()) {
            return chain.proceed(original);
        }

        Request authenticated = original.newBuilder()
                .header("Authorization", "Bearer " + token)
                .build();
        return chain.proceed(authenticated);
    }
}
