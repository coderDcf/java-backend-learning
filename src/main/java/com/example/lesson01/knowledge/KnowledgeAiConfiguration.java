package com.example.lesson01.knowledge;

import io.qdrant.client.QdrantClient;
import io.qdrant.client.QdrantGrpcClient;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.qdrant.QdrantVectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "app.knowledge", name = "enabled", havingValue = "true")
public class KnowledgeAiConfiguration {
    @Bean
    public EmbeddingModel knowledgeEmbeddingModel(KnowledgeProperties properties) {
        OpenAiApi api = OpenAiApi.builder()
                .apiKey(properties.embedding().apiKey())
                .baseUrl(properties.embedding().baseUrl())
                .build();
        OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
                .model(properties.embedding().model())
                .dimensions(properties.embedding().dimensions())
                .build();
        return new OpenAiEmbeddingModel(api, MetadataMode.NONE, options);
    }

    @Bean(destroyMethod = "close")
    public QdrantClient qdrantClient(KnowledgeProperties properties) {
        QdrantGrpcClient grpcClient = QdrantGrpcClient.newBuilder(
                        properties.qdrant().host(),
                        properties.qdrant().grpcPort(),
                false,
                false
                )
                .build();
        return new QdrantClient(grpcClient);
    }

    @Bean
    public VectorStore knowledgeVectorStore(
            QdrantClient qdrantClient,
            EmbeddingModel knowledgeEmbeddingModel,
            KnowledgeProperties properties
    ) {
        return QdrantVectorStore.builder(qdrantClient, knowledgeEmbeddingModel)
                .collectionName(properties.qdrant().collection())
                .initializeSchema(false)
                .build();
    }
}
