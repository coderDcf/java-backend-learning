package com.example.lesson01.knowledge;

import io.qdrant.client.QdrantClient;
import io.qdrant.client.grpc.Points;
import com.example.lesson01.observability.ExternalCallMetrics;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(prefix = "app.knowledge", name = "enabled", havingValue = "true")
public class SpringAiKnowledgeVectorIndex implements KnowledgeVectorIndex {
    private final VectorStore vectorStore;
    private final QdrantClient qdrantClient;
    private final String collection;
    private final ExternalCallMetrics externalCallMetrics;

    public SpringAiKnowledgeVectorIndex(
            VectorStore knowledgeVectorStore,
            QdrantClient qdrantClient,
            KnowledgeProperties properties,
            ExternalCallMetrics externalCallMetrics
    ) {
        this.vectorStore = knowledgeVectorStore;
        this.qdrantClient = qdrantClient;
        this.collection = properties.qdrant().collection();
        this.externalCallMetrics = externalCallMetrics;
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
        externalCallMetrics.observe("knowledge-vector", "add", () -> vectorStore.add(documents));
    }

    @Override
    public void delete(List<String> vectorIds) {
        if (!vectorIds.isEmpty()) {
            externalCallMetrics.observe("qdrant", "delete", () -> vectorStore.delete(vectorIds));
        }
    }

    @Override
    public Set<String> existingIds(List<String> vectorIds) {
        if (vectorIds.isEmpty()) {
            return Set.of();
        }
        return externalCallMetrics.observe("qdrant", "retrieve", () -> {
        try {
            Set<String> existing = new HashSet<>();
            for (int offset = 0; offset < vectorIds.size(); offset += 256) {
                int end = Math.min(offset + 256, vectorIds.size());
                List<Points.PointId> pointIds = vectorIds.subList(offset, end).stream()
                        .map(UUID::fromString)
                        .map(io.qdrant.client.PointIdFactory::id)
                        .toList();
                List<Points.RetrievedPoint> points = qdrantClient.retrieveAsync(
                        collection,
                        pointIds,
                        false,
                        false,
                        null
                ).get(20, TimeUnit.SECONDS);
                for (Points.RetrievedPoint point : points) {
                    if (point.hasId() && point.getId().getPointIdOptionsCase()
                            == Points.PointId.PointIdOptionsCase.UUID) {
                        existing.add(point.getId().getUuid());
                    }
                }
            }
            return Set.copyOf(existing);
        }
        catch (Exception error) {
            throw new IllegalStateException("检查 Qdrant 向量状态失败", error);
        }
        });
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
        return externalCallMetrics.observe(
                "knowledge-vector",
                "search",
                () -> vectorStore.similaritySearch(request)
        ).stream()
                .map(document -> new VectorMatch(
                        document.getId(),
                        document.getText(),
                        document.getScore() == null ? 0 : document.getScore()
                ))
                .toList();
    }
}
