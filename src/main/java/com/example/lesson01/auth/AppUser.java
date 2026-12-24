package com.example.lesson01.auth;

public record AppUser(
        long id,
        String username,
        String passwordHash,
        String displayName,
        String role,
        boolean enabled
) {
}
