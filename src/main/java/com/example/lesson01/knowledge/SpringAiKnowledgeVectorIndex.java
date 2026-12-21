package com.example.lesson01.knowledge;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
@ConditionalOnProperty(prefix = "app.knowledge", name = "enabled", havingValue = "true")
public class SpringAiKnowledgeVectorIndex implements KnowledgeVectorIndex {
    private final VectorStore vectorStore;

    public SpringAiKnowledgeVectorIndex(VectorStore knowledgeVectorStore) {
        this.vectorStore = knowledgeVectorStore;
    }

    @Override
    public void add(KnowledgeDocument document, List<KnowledgeChunkDraft> chunks) {
        List<Document> documents = chunks.stream()
                .map(chunk -> new Document(
                        chunk.vectorId(),
                        chunk.content(),
                        Map.of(
                                "knowledgeBaseId", document.knowledgeBaseId(),
                                "documentId", document.id(),
                                "fileName", document.fileName(),
                                "chunkIndex", chunk.index()
                        )
                ))
                .toList();
        vectorStore.add(documents);
    }

    @Override
    public void delete(List<String> vectorIds) {
        if (!vectorIds.isEmpty()) {
            vectorStore.delete(vectorIds);
        }
    }

    @Override
    public List<VectorMatch> search(
            long knowledgeBaseId,
            String query,
            int topK,
            double similarityThreshold
    ) {
        SearchRequest request = SearchRequest.builder()
                .query(query)
                .topK(topK)
                .similarityThreshold(similarityThreshold)
                .filterExpression("knowledgeBaseId == '" + knowledgeBaseId + "'")
                .build();
        return vectorStore.similaritySearch(request).stream()
                .map(document -> new VectorMatch(
                        document.getId(),
                        document.getText(),
                        document.getScore() == null ? 0 : document.getScore()
                ))
                .toList();
    }
}
