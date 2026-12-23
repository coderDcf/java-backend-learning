package com.example.lesson01.knowledge;

import java.util.List;
import java.util.Set;

public interface KnowledgeVectorIndex {
    void add(KnowledgeDocument document, List<KnowledgeChunkDraft> chunks);

    void delete(List<String> vectorIds);

    Set<String> existingIds(List<String> vectorIds);

    List<VectorMatch> search(long knowledgeBaseId, String query, int topK, double similarityThreshold);

    record VectorMatch(String vectorId, String content, double score) {
    }
}
