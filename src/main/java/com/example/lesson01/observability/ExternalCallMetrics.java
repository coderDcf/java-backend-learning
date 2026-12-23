package com.example.lesson01.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.SignalType;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

@Component
public class ExternalCallMetrics {
    private static final Logger LOGGER = LoggerFactory.getLogger(ExternalCallMetrics.class);

    private final MeterRegistry meterRegistry;
    private final ObservabilityProperties properties;

    public ExternalCallMetrics(MeterRegistry meterRegistry, ObservabilityProperties properties) {
        this.meterRegistry = meterRegistry;
        this.properties = properties;
    }

    public <T> T observe(String service, String operation, Supplier<T> action) {
        long startedAt = System.nanoTime();
        try {
            T result = action.get();
            record(service, operation, "success", startedAt);
            return result;
        }
        catch (RuntimeException error) {
            record(service, operation, "error", startedAt);
            LOGGER.error(
                    "外部调用失败 service={} operation={} durationMs={}",
                    service,
                    operation,
                    elapsedMillis(startedAt),
                    error
            );
            throw error;
        }
    }

    public void observe(String service, String operation, Runnable action) {
        observe(service, operation, () -> {
            action.run();
            return null;
        });
    }

    public <T> Flux<T> observeFlux(String service, String operation, Supplier<Flux<T>> source) {
        return Flux.defer(() -> {
            long startedAt = System.nanoTime();
            AtomicReference<String> outcome = new AtomicReference<>("success");
            try {
                return source.get()
                        .doOnError(error -> {
                            outcome.set("error");
                            LOGGER.error(
                                    "外部流式调用失败 service={} operation={} durationMs={}",
                                    service,
                                    operation,
                                    elapsedMillis(startedAt),
                                    error
                            );
                        })
                        .doFinally(signalType -> {
                            if (signalType == SignalType.CANCEL) {
                                outcome.set("cancelled");
                            }
                            record(service, operation, outcome.get(), startedAt);
                        });
            }
            catch (RuntimeException error) {
                record(service, operation, "error", startedAt);
                LOGGER.error(
                        "创建外部流式调用失败 service={} operation={} durationMs={}",
                        service,
                        operation,
                        elapsedMillis(startedAt),
                        error
                );
                return Flux.error(error);
            }
        });
    }

    private void record(String service, String operation, String outcome, long startedAt) {
        long durationNanos = System.nanoTime() - startedAt;
        Timer.builder("app.external.duration")
                .description("External dependency call duration")
                .tags("service", service, "operation", operation, "outcome", outcome)
                .register(meterRegistry)
                .record(durationNanos, TimeUnit.NANOSECONDS);
        Counter.builder("app.external.calls")
                .description("External dependency call count")
                .tags("service", service, "operation", operation, "outcome", outcome)
                .register(meterRegistry)
                .increment();

        Duration threshold = properties.slowCallThreshold(service);
        if (durationNanos >= threshold.toNanos()) {
            LOGGER.warn(
                    "外部调用超过阈值 service={} operation={} outcome={} durationMs={} thresholdMs={}",
                    service,
                    operation,
                    outcome,
                    TimeUnit.NANOSECONDS.toMillis(durationNanos),
                    threshold.toMillis()
            );
        }
    }

    private long elapsedMillis(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }
}
