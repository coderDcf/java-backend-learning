package com.example.lesson01.agent.web;

public record AssistantStatusResponse(
        String provider,
        String model,
        boolean configured
) {
}
