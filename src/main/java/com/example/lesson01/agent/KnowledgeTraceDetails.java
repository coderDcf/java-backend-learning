package com.example.lesson01.agent;

public record KnowledgeTraceDetails(
        String id,
        String query,
        String status,
        int resultCount,
        Long durationMs,
        String errorMessage
) {
    public static KnowledgeTraceDetails started(String id, String query) {
        return new KnowledgeTraceDetails(id, query, "RUNNING", 0, null, null);
    }

    public KnowledgeTraceDetails completed(int resultCount, long durationMs) {
        return new KnowledgeTraceDetails(id, query, "SUCCESS", resultCount, durationMs, null);
    }

    public KnowledgeTraceDetails failed(String errorMessage, long durationMs) {
        return new KnowledgeTraceDetails(id, query, "FAILED", 0, durationMs, errorMessage);
    }
}
