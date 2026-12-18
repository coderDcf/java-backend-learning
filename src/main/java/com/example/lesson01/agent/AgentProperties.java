package com.example.lesson01.agent;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.ai")
public record AgentProperties(
        String provider,
        String model,
        String apiKey
) {
    public boolean isQwenConfigured() {
        return "qwen".equalsIgnoreCase(provider) && apiKey != null && !apiKey.isBlank();
    }
}
