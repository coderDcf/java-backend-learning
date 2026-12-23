package com.example.lesson01.knowledge;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

@Component
@ConditionalOnProperty(
        prefix = "app.knowledge",
        name = "enabled",
        havingValue = "false",
        matchIfMissing = true
)
public class DisabledKnowledgeVectorIndex implements KnowledgeVectorIndex {
    @Override
    public void add(KnowledgeDocument document, List<KnowledgeChunkDraft> chunks) {
        throw new IllegalStateException("知识库向量索引尚未启用");
    }

    @Override
    public void delete(List<String> vectorIds) {
    }

    @Override
    public Set<String> existingIds(List<String> vectorIds) {
        return Set.copyOf(vectorIds);
    }

    @Override
    public List<VectorMatch> search(
            long knowledgeBaseId,
            String query,
            int topK,
            double similarityThreshold
    ) {
        return List.of();
    }
}
