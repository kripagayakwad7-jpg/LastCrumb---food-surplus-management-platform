package com.lastcrumb.android.data.repository;

import androidx.annotation.NonNull;
import com.google.gson.Gson;
import com.lastcrumb.android.data.model.ApiError;
import com.lastcrumb.android.data.model.AuthResponse;
import com.lastcrumb.android.data.model.LoginRequest;
import com.lastcrumb.android.data.model.UserRole;
import com.lastcrumb.android.data.network.AuthApi;
import com.lastcrumb.android.data.storage.TokenStorage;
import java.io.IOException;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AuthRepository {

    public interface LoginCallback {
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

    public void login(String email, String password, LoginCallback callback) {
        authApi.login(new LoginRequest(email.trim(), password)).enqueue(new Callback<>() {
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
                callback.onError(parseErrorMessage(response));
            }

            @Override
            public void onFailure(@NonNull Call<AuthResponse> call, @NonNull Throwable t) {
                callback.onError("Cannot reach server. Is the backend running?");
            }
        });
    }

    private String parseErrorMessage(Response<AuthResponse> response) {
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
                ? "Invalid email or password"
                : "Sign in failed (HTTP " + response.code() + ")";
    }
}
