package com.lastcrumb.android.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.gson.Gson;
import com.lastcrumb.android.data.model.ApiError;
import com.lastcrumb.android.data.model.AuthResponse;
import com.lastcrumb.android.data.model.LoginRequest;
import com.lastcrumb.android.data.model.RegisterRequest;
import com.lastcrumb.android.data.model.UserRole;
import com.lastcrumb.android.data.model.UserSummary;
import com.lastcrumb.android.data.network.AuthApi;
import com.lastcrumb.android.data.storage.TokenStorage;
import java.io.IOException;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AuthRepository {

    public interface AuthCallback {
        void onSuccess(UserRole role, String email);

        void onError(String message);
    }

    private final AuthApi authApi;
    private final TokenStorage tokenStorage;
    private final Gson gson = new Gson();

    public AuthRepository(AuthApi authApi, TokenStorage tokenStorage) {
        this.authApi = authApi;
        this.tokenStorage = tokenStorage;
    }

    public boolean hasValidSession() {
        return tokenStorage.hasValidSession(System.currentTimeMillis());
    }

    public UserRole getSavedRole() {
        return tokenStorage.getRole();
    }

    public String getSavedEmail() {
        return tokenStorage.getEmail();
    }

    public void logout() {
        tokenStorage.clear();
    }

    /**
     * Triggers an authenticated check so expired or revoked JWTs are caught by
     * SessionExpirationInterceptor (HTTP 401). Network failures leave the session intact.
     */
    public void verifySessionInBackground() {
        authApi.me().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<UserSummary> call, @NonNull Response<UserSummary> response) {
                // 401 is handled centrally by SessionExpirationInterceptor.
            }

            @Override
            public void onFailure(@NonNull Call<UserSummary> call, @NonNull Throwable t) {
                // Ignore transient offline failures; do not wipe the saved session.
            }
        });
    }

    public void register(
            String email, String password, @Nullable String phone, UserRole role, AuthCallback callback) {
        if (role != UserRole.CUSTOMER && role != UserRole.RESTAURANT) {
            callback.onError("Only Customer or Restaurant accounts can be created");
            return;
        }
        RegisterRequest request = new RegisterRequest(email.trim(), password, phone, role);
        enqueueAuth(authApi.register(request), callback, "Registration failed");
    }

    public void login(String email, String password, AuthCallback callback) {
        enqueueAuth(authApi.login(new LoginRequest(email.trim(), password)), callback, "Invalid email or password");
    }

    private void enqueueAuth(Call<AuthResponse> call, AuthCallback callback, String default401Message) {
        call.enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<AuthResponse> call, @NonNull Response<AuthResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().user != null) {
                    AuthResponse body = response.body();
                    tokenStorage.saveSession(
                            body.accessToken,
                            body.expiresAt,
                            body.user.id,
                            body.user.email,
                            body.user.role);
                    callback.onSuccess(body.user.role, body.user.email);
                    return;
                }
                callback.onError(parseErrorMessage(response, default401Message));
            }

            @Override
            public void onFailure(@NonNull Call<AuthResponse> call, @NonNull Throwable t) {
                callback.onError("Cannot reach server. Is the backend running?");
            }
        });
    }

    private String parseErrorMessage(Response<AuthResponse> response, String default401Message) {
        if (response.errorBody() != null) {
            try {
                String raw = response.errorBody().string();
                ApiError error = gson.fromJson(raw, ApiError.class);
                if (error != null && error.message != null && !error.message.isBlank()) {
                    return error.message;
                }
            } catch (IOException | RuntimeException ignored) {
                // Fall back to generic message below.
            }
        }
        return response.code() == 401
                ? default401Message
                : "Request failed (HTTP " + response.code() + ")";
    }
}
