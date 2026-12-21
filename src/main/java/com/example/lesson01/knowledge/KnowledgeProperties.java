package com.example.lesson01.knowledge;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.knowledge")
public record KnowledgeProperties(
        boolean enabled,
        String storagePath,
        int chunkSize,
        int minChunkSizeChars,
        int maxNumChunks,
        int topK,
        double similarityThreshold,
        Embedding embedding,
        Qdrant qdrant
) {
    public record Embedding(
            String apiKey,
            String baseUrl,
            String model,
            int dimensions
    ) {
    }

    public record Qdrant(
            String host,
            int grpcPort,
            String collection
    ) {
    }
}
