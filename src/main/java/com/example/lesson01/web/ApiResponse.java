package com.example.lesson01.web;

import org.springframework.http.HttpStatus;

public record ApiResponse<T>(
        int code,
        boolean success,
        String message,
        T data
) {
    public static <T> ApiResponse<T> success(HttpStatus status, String message, T data) {
        return new ApiResponse<>(status.value(), true, message, data);
    }

    public static ApiResponse<Void> success(HttpStatus status, String message) {
        return new ApiResponse<>(status.value(), true, message, null);
    }

    public static ApiResponse<Void> error(HttpStatus status, String message) {
        return new ApiResponse<>(status.value(), false, message, null);
    }
}
