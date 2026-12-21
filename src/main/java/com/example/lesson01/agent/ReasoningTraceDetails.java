package com.example.lesson01.agent;

import java.util.List;

public record ReasoningTraceDetails(
        String summary,
        String content,
        String model,
        long durationMs,
        int citationCount,
        int toolCount,
        List<ThinkingStepDetails> steps
) {
}
