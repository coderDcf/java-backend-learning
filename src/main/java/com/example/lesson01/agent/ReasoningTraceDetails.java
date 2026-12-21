package com.example.lesson01.agent;

public record ReasoningTraceDetails(
        String summary,
        String model,
        long durationMs,
        int citationCount,
        int toolCount
) {
}
