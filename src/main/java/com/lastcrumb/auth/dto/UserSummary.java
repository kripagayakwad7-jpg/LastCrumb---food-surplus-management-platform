package com.lastcrumb.auth.dto;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;

public record UserSummary(
        Long id,
        String email,
        UserRole role,
        boolean phoneVerified) {

    public static UserSummary from(User user) {
        return new UserSummary(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.isPhoneVerified());
    }
}
