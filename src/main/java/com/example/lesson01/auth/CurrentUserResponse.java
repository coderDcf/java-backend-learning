package com.example.lesson01.auth;

public record CurrentUserResponse(
        long id,
        String username,
        String displayName,
        String role
) {
    public static CurrentUserResponse from(AppUserPrincipal principal) {
        return new CurrentUserResponse(
                principal.id(),
                principal.getUsername(),
                principal.displayName(),
                principal.role()
        );
    }
}
