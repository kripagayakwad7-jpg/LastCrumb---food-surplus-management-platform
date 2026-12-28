package com.lastcrumb.android.data.storage;

import androidx.annotation.Nullable;
import com.lastcrumb.android.data.model.UserRole;

public interface TokenStorage {

    void saveSession(String accessToken, String expiresAtIso, long userId, String email, UserRole role);

    @Nullable
    String getAccessToken();

    @Nullable
    String getExpiresAtIso();

    @Nullable
    String getEmail();

    @Nullable
    UserRole getRole();

    boolean hasValidSession(long nowEpochMillis);

    void clear();
}
