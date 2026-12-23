package com.example.lesson01.evaluation;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class EvaluationTraceContext {
    private final long agentId;
    private final String sessionId;
    private final String taskId;
    private final String provider;
    private final String model;
    private final String userMessage;
    private final LocalDateTime startedAt;
    private final long startedAtNanos;
    private final AtomicInteger sequence = new AtomicInteger();
    private final AtomicBoolean finished = new AtomicBoolean();
    private final List<EventDraft> events = Collections.synchronizedList(new ArrayList<>());

    EvaluationTraceContext(
            long agentId,
            String sessionId,
            String taskId,
            String provider,
            String model,
            String userMessage
    ) {
        this.agentId = agentId;
        this.sessionId = sessionId;
        this.taskId = taskId;
        this.provider = provider;
        this.model = model;
        this.userMessage = userMessage;
        this.startedAt = LocalDateTime.now();
        this.startedAtNanos = System.nanoTime();
    }

    void addEvent(
            String eventType,
            String stage,
            String title,
            String payloadJson,
            Long durationMs
    ) {
        if (finished.get()) {
            return;
        }
        events.add(new EventDraft(
                sequence.incrementAndGet(),
                eventType,
                stage,
                title,
                payloadJson,
                durationMs,
                elapsedMillis(),
                LocalDateTime.now()
        ));
    }

    boolean markFinished() {
        return finished.compareAndSet(false, true);
    }

    long elapsedMillis() {
        return Math.max(0, (System.nanoTime() - startedAtNanos) / 1_000_000);
    }

    String sessionId() {
        return sessionId;
    }

    long agentId() {
        return agentId;
    }

    String taskId() {
        return taskId;
    }

    String provider() {
        return provider;
    }

    String model() {
        return model;
    }

    String userMessage() {
        return userMessage;
    }

    LocalDateTime startedAt() {
        return startedAt;
    }

    List<EventDraft> events() {
        synchronized (events) {
            return List.copyOf(events);
        }
    }

    record EventDraft(
            int sequence,
            String eventType,
            String stage,
            String title,
            String payloadJson,
            Long durationMs,
            long offsetMs,
            LocalDateTime createdAt
    ) {
    }
}
