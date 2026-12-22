package com.example.lesson01.agent.runtime;

import org.junit.jupiter.api.Test;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class ActiveGenerationRegistryTest {
    @Test
    void shouldCancelOnlyTheMatchingModelSubscription() {
        ActiveGenerationRegistry registry = new ActiveGenerationRegistry();
        ActiveGenerationRegistry.ActiveGeneration first = registry.register(1L, "session-first", "task-first");
        ActiveGenerationRegistry.ActiveGeneration second = registry.register(2L, "session-second", "task-second");
        AtomicBoolean firstModelCancelled = new AtomicBoolean();
        AtomicBoolean secondModelCancelled = new AtomicBoolean();

        Disposable firstSubscription = Flux.never()
                .doOnCancel(() -> firstModelCancelled.set(true))
                .takeUntilOther(first.cancellationSignal())
                .subscribe();
        Disposable secondSubscription = Flux.never()
                .doOnCancel(() -> secondModelCancelled.set(true))
                .takeUntilOther(second.cancellationSignal())
                .subscribe();

        assertThat(registry.cancel(1L, "session-first", "task-first")).isTrue();
        assertThat(firstModelCancelled).isTrue();
        assertThat(secondModelCancelled).isFalse();
        assertThat(registry.cancel(1L, "session-first", "task-first")).isFalse();
        assertThat(registry.cancel(2L, "session-first", "task-first")).isFalse();

        first.close();
        second.close();
        firstSubscription.dispose();
        secondSubscription.dispose();
    }
}
