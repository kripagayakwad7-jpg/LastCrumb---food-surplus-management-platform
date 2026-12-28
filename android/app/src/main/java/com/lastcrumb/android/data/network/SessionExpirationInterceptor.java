package com.lastcrumb.android.data.network;

import androidx.annotation.NonNull;
import com.lastcrumb.android.data.storage.TokenStorage;
import java.io.IOException;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Clears the stored token and triggers re-login when any signed-in request returns HTTP 401.
 * Explicitly skips login and register, where 401 means wrong credentials rather than expiry.
 */
public class SessionExpirationInterceptor implements Interceptor {

    public interface ExpiryListener {
        void onSessionExpired();
    }

    private final TokenStorage tokenStorage;
    private final ExpiryListener expiryListener;

    public SessionExpirationInterceptor(TokenStorage tokenStorage, ExpiryListener expiryListener) {
        this.tokenStorage = tokenStorage;
        this.expiryListener = expiryListener;
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        Response response = chain.proceed(request);

        String path = request.url().encodedPath();
        boolean isAuthEntry = path.endsWith("/api/v1/auth/login") || path.endsWith("/api/v1/auth/register");
        boolean sentAuthHeader = request.header("Authorization") != null;

        if (!isAuthEntry && sentAuthHeader && response.code() == 401) {
            tokenStorage.clear();
            expiryListener.onSessionExpired();
        }
        return response;
    }
}
