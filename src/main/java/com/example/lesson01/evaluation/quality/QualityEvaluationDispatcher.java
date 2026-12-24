package com.example.lesson01.evaluation.quality;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class QualityEvaluationDispatcher {
    private static final Logger LOGGER = LoggerFactory.getLogger(QualityEvaluationDispatcher.class);

    private final QualityEvaluationRepository repository;
    private final QualityEvaluationRunner runner;
    private final ThreadPoolTaskExecutor executor;
    private final Set<Long> submittedIds = ConcurrentHashMap.newKeySet();

    public QualityEvaluationDispatcher(
            QualityEvaluationRepository repository,
            QualityEvaluationRunner runner,
            @Qualifier("qualityEvaluationTaskExecutor") ThreadPoolTaskExecutor executor
    ) {
        this.repository = repository;
        this.runner = runner;
        this.executor = executor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recover() {
        int recovered = repository.requeueInterruptedExperiments();
        if (recovered > 0) {
            LOGGER.info("恢复 {} 个中断的质量评测批次", recovered);
        }
        dispatch();
    }

    @Scheduled(fixedDelayString = "${app.quality-evaluation.poll-interval-ms:5000}")
    public void dispatch() {
        repository.listQueuedExperimentIds(20).forEach(this::submit);
    }

    public boolean submit(long experimentId) {
        if (!submittedIds.add(experimentId)) {
            return false;
        }
        try {
            executor.execute(() -> {
                try {
                    runner.run(experimentId);
                }
                finally {
                    submittedIds.remove(experimentId);
                }
            });
            return true;
        }
        catch (TaskRejectedException error) {
            submittedIds.remove(experimentId);
            LOGGER.warn("质量评测执行队列已满，将由后续扫描重试: experimentId={}", experimentId);
            return false;
        }
    }
}
