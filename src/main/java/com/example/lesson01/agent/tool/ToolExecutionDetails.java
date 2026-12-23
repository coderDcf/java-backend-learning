package com.example.lesson01.agent.tool;

import java.time.LocalDateTime;

public record ToolExecutionDetails(
        String id,
        String name,
        String sourceType,
        String status,
        String request,
        String response,
        Long durationMs,
        LocalDateTime startedAt
) {
    public static ToolExecutionDetails started(
            long id,
            String name,
            String request,
            LocalDateTime startedAt
    ) {
        return started(id, name, "LOCAL", request, startedAt);
    }

    public static ToolExecutionDetails started(
            long id,
            String name,
            String sourceType,
            String request,
            LocalDateTime startedAt
    ) {
        return new ToolExecutionDetails(
                Long.toString(id),
                name,
                sourceType,
                "RUNNING",
                request,
                null,
                null,
                startedAt
        );
    }

    public ToolExecutionDetails completed(String response, long durationMs) {
        return new ToolExecutionDetails(
                id,
                name,
                sourceType,
                "SUCCESS",
                request,
                response,
                durationMs,
                startedAt
        );
    }

    public ToolExecutionDetails failed(String errorMessage, long durationMs) {
        return new ToolExecutionDetails(
                id,
                name,
                sourceType,
                "FAILED",
                request,
                errorMessage,
                durationMs,
                startedAt
        );
    }
}
