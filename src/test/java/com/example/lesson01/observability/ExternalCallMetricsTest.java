package com.example.lesson01.observability;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExternalCallMetricsTest {
    @Test
    void shouldRecordSuccessfulAndFailedCalls() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        ExternalCallMetrics metrics = new ExternalCallMetrics(
                registry,
                new ObservabilityProperties(Duration.ofSeconds(2), Duration.ofSeconds(5), Map.of())
        );

        assertThat(metrics.observe("test-service", "read", () -> "ok")).isEqualTo("ok");
        assertThatThrownBy(() -> metrics.observe(
                "test-service",
                "read",
                () -> {
                    throw new IllegalStateException("failed");
                }
        )).isInstanceOf(IllegalStateException.class);

        assertThat(registry.get("app.external.calls")
                .tags("service", "test-service", "operation", "read", "outcome", "success")
                .counter()
                .count()).isEqualTo(1);
        assertThat(registry.get("app.external.calls")
                .tags("service", "test-service", "operation", "read", "outcome", "error")
                .counter()
                .count()).isEqualTo(1);
        assertThat(registry.get("app.external.duration")
                .tags("service", "test-service", "operation", "read", "outcome", "success")
                .timer()
                .count()).isEqualTo(1);
    }
}
