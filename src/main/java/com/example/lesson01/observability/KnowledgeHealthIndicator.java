package com.example.lesson01.observability;

import com.example.lesson01.knowledge.KnowledgeProperties;
import io.qdrant.client.QdrantClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component("knowledge")
public class KnowledgeHealthIndicator implements HealthIndicator {
    private final KnowledgeProperties properties;
    private final ObjectProvider<QdrantClient> qdrantClient;
    private final ExternalCallMetrics metrics;

    public KnowledgeHealthIndicator(
            KnowledgeProperties properties,
            ObjectProvider<QdrantClient> qdrantClient,
            ExternalCallMetrics metrics
    ) {
        this.properties = properties;
        this.qdrantClient = qdrantClient;
        this.metrics = metrics;
    }

    @Override
    public Health health() {
        if (!properties.enabled()) {
            return Health.up().withDetail("enabled", false).build();
        }
        QdrantClient client = qdrantClient.getIfAvailable();
        if (client == null) {
            return Health.down().withDetail("reason", "Qdrant 客户端未创建").build();
        }
        try {
            metrics.observe("qdrant", "health", () -> {
                try {
                    client.healthCheckAsync().get(3, TimeUnit.SECONDS);
                    return null;
                }
                catch (Exception error) {
                    throw new IllegalStateException("Qdrant 健康检查失败", error);
                }
            });
            return Health.up()
                    .withDetail("host", properties.qdrant().host())
                    .withDetail("collection", properties.qdrant().collection())
                    .build();
        }
        catch (RuntimeException error) {
            return Health.down(error)
                    .withDetail("host", properties.qdrant().host())
                    .build();
        }
    }
}
