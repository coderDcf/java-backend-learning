package com.example.lesson01.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.auth")
public record AuthProperties(
        boolean enabled,
        BootstrapUser bootstrapAdmin,
        BootstrapUser bootstrapUser
) {
    public record BootstrapUser(String username, String password, String displayName) {
    }
}
