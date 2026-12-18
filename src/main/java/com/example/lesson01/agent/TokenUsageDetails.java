package com.example.lesson01.agent;

import org.springframework.ai.chat.metadata.Usage;

public record TokenUsageDetails(
        int promptTokens,
        int completionTokens,
        int totalTokens
) {
    public static TokenUsageDetails from(Usage usage) {
        int promptTokens = valueOrZero(usage.getPromptTokens());
        int completionTokens = valueOrZero(usage.getCompletionTokens());
        int totalTokens = valueOrZero(usage.getTotalTokens());
        return new TokenUsageDetails(promptTokens, completionTokens, totalTokens);
    }

    public boolean hasTokens() {
        return totalTokens > 0;
    }

    private static int valueOrZero(Integer value) {
        return value == null ? 0 : value;
    }
}
