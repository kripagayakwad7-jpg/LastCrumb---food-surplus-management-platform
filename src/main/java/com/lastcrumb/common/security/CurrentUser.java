package com.lastcrumb.common.security;

import com.lastcrumb.auth.entity.UserRole;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Extracts caller identity strictly from a verified JWT — never from request bodies or headers.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }

    public static UserRole role(Jwt jwt) {
        return UserRole.valueOf(jwt.getClaimAsString("role"));
    }
}
