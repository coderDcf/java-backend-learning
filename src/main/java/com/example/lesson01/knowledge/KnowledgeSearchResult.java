package com.example.lesson01.knowledge;

public record KnowledgeSearchResult(
        long chunkId,
        long documentId,
        String fileName,
        Integer pageNumber,
        String sectionTitle,
        String excerpt,
        Integer tokenCount,
        double score
) {
}
