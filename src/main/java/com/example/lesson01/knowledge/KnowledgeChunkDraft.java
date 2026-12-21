package com.example.lesson01.knowledge;

record KnowledgeChunkDraft(
        int index,
        String vectorId,
        String content,
        int tokenCount,
        Integer pageNumber,
        String sectionTitle
) {
}
