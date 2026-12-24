package com.example.lesson01.auth;

public record CsrfTokenResponse(String headerName, String parameterName, String token) {
}
