package com.example.lesson01.observability;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Map;

@ConfigurationProperties(prefix = "app.observability")
public record ObservabilityProperties(
        Duration requestSlowThreshold,
        Duration defaultSlowCallThreshold,
        Map<String, Duration> slowCallThresholds
) {
    public ObservabilityProperties {
        requestSlowThreshold = requestSlowThreshold == null ? Duration.ofSeconds(2) : requestSlowThreshold;
        defaultSlowCallThreshold = defaultSlowCallThreshold == null
                ? Duration.ofSeconds(5)
                : defaultSlowCallThreshold;
        slowCallThresholds = slowCallThresholds == null ? Map.of() : Map.copyOf(slowCallThresholds);
    }

    public Duration slowCallThreshold(String service) {
        return slowCallThresholds.getOrDefault(service, defaultSlowCallThreshold);
    }
}
