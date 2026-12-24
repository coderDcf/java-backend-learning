package com.example.lesson01.evaluation;

import java.time.LocalDateTime;
import java.util.List;

public final class EvaluationModels {
    private EvaluationModels() {
    }

    public record RunSummary(
            long id,
            long agentId,
            String sessionId,
            String taskId,
            String status,
            String provider,
            String model,
            String userMessage,
            String responsePreview,
            Integer promptTokens,
            Integer completionTokens,
            Integer totalTokens,
            long durationMs,
            int eventCount,
            LocalDateTime startedAt,
            LocalDateTime completedAt
    ) {
    }

    public record RunPage(
            List<RunSummary> items,
            int page,
            int pageSize,
            boolean hasMore
    ) {
    }

    public record TraceEvent(
            long id,
            int sequence,
            String eventType,
            String stage,
            String title,
            String payloadJson,
            Long durationMs,
            long offsetMs,
            LocalDateTime createdAt
    ) {
    }

    public record RunDetails(
            long id,
            long agentId,
            String sessionId,
            String taskId,
            String status,
            String provider,
            String model,
            String userMessage,
            String responseText,
            String errorMessage,
            Integer promptTokens,
            Integer completionTokens,
            Integer totalTokens,
            long durationMs,
            int eventCount,
            LocalDateTime startedAt,
            LocalDateTime completedAt,
            List<TraceEvent> events
    ) {
    }
}
