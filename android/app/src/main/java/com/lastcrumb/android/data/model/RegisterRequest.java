package com.lastcrumb.android.data.model;

import androidx.annotation.Nullable;

public class RegisterRequest {

    public final String email;
    public final String password;
    @Nullable
    public final String phone;
    public final UserRole role;

    public RegisterRequest(String email, String password, @Nullable String phone, UserRole role) {
        this.email = email;
        this.password = password;
        this.phone = (phone == null || phone.isBlank()) ? null : phone.trim();
        this.role = role;
    }
}
