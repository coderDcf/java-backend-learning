package com.example.lesson01.knowledge;

import java.time.LocalDateTime;

public record KnowledgeDocumentSummary(
        long id,
        long knowledgeBaseId,
        String fileName,
        String contentType,
        long sizeBytes,
        String status,
        int chunkCount,
        int progress,
        String errorMessage,
        LocalDateTime indexedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
