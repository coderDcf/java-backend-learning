package com.example.lesson01.knowledge;

import java.time.LocalDateTime;

public record KnowledgeBaseSummary(
        long id,
        String slug,
        String name,
        String description,
        int documentCount,
        int readyDocumentCount,
        int processingDocumentCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
