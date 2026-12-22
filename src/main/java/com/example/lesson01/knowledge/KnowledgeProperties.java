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
        Relevance relevance,
        Embedding embedding,
        Qdrant qdrant
) {
    public KnowledgeProperties {
        if (relevance == null) {
            relevance = Relevance.defaults();
        }
    }

    public record Relevance(
            double vectorWeight,
            double lexicalWeight,
            double strongVectorThreshold,
            double minLexicalScore,
            double minFinalScore,
            double minTopScoreGap,
            double weakAmbiguityCeiling
    ) {
        public static Relevance defaults() {
            return new Relevance(0.75, 0.25, 0.72, 0.08, 0.46, 0.02, 0.52);
        }
    }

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
