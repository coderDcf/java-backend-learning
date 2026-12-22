package com.example.lesson01.agent.runtime;

import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class ActiveGenerationRegistry {
    private final ConcurrentMap<GenerationKey, ActiveGeneration> activeGenerations = new ConcurrentHashMap<>();

    public ActiveGeneration register(long agentId, String sessionId, String taskId) {
        GenerationKey key = new GenerationKey(agentId, sessionId, taskId);
        ActiveGeneration generation = new ActiveGeneration(key, this);
        if (activeGenerations.putIfAbsent(key, generation) != null) {
            throw new IllegalStateException("当前任务正在生成回答: " + taskId);
        }
        return generation;
    }

    public boolean cancel(long agentId, String sessionId, String taskId) {
        ActiveGeneration generation = activeGenerations.get(new GenerationKey(agentId, sessionId, taskId));
        return generation != null && generation.cancel();
    }

    private void remove(ActiveGeneration generation) {
        activeGenerations.remove(generation.key, generation);
    }

    private record GenerationKey(long agentId, String sessionId, String taskId) {
    }

    public static final class ActiveGeneration implements AutoCloseable {
        private final GenerationKey key;
        private final ActiveGenerationRegistry registry;
        private final Sinks.Empty<Void> cancellation = Sinks.empty();
        private final AtomicBoolean cancellationRequested = new AtomicBoolean();

        private ActiveGeneration(GenerationKey key, ActiveGenerationRegistry registry) {
            this.key = key;
            this.registry = registry;
        }

        public Mono<Void> cancellationSignal() {
            return cancellation.asMono();
        }

        public boolean cancellationRequested() {
            return cancellationRequested.get();
        }

        private boolean cancel() {
            if (!cancellationRequested.compareAndSet(false, true)) {
                return false;
            }
            cancellation.tryEmitEmpty();
            return true;
        }

        @Override
        public void close() {
            registry.remove(this);
        }
    }
}
