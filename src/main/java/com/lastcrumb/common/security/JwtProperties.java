package com.lastcrumb.common.security;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "lastcrumb.security.jwt")
public record JwtProperties(
        String secret,
        String issuer,
        long accessTokenMinutes) {

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET must be set to at least 32 bytes (UTF-8) before starting the app.");
        }
        if (issuer == null || issuer.isBlank()) {
            issuer = "lastcrumb";
        }
        if (accessTokenMinutes <= 0) {
            accessTokenMinutes = 60;
        }
    }
}
