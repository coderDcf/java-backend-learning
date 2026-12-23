package com.example.lesson01.observability;

import com.example.lesson01.knowledge.KnowledgeRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class KnowledgeQueueMetrics {
    private static final List<String> STATUSES = List.of(
            "QUEUED",
            "PROCESSING",
            "CLEANUP_PENDING",
            "ROLLBACK_PENDING",
            "FAILED"
    );

    public KnowledgeQueueMetrics(MeterRegistry meterRegistry, KnowledgeRepository repository) {
        for (String status : STATUSES) {
            Gauge.builder("app.knowledge.jobs", repository, value -> value.countJobsByStatus(status))
                    .description("Knowledge ingestion jobs by status")
                    .tag("status", status)
                    .register(meterRegistry);
        }
    }
}
