package com.example.lesson01.knowledge;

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
public class KnowledgeTaskDispatcher {
    private static final Logger LOGGER = LoggerFactory.getLogger(KnowledgeTaskDispatcher.class);
    private static final int DISPATCH_BATCH_SIZE = 100;

    private final KnowledgeRepository repository;
    private final KnowledgeIngestionService ingestionService;
    private final ThreadPoolTaskExecutor executor;
    private final Set<Long> submittedJobIds = ConcurrentHashMap.newKeySet();

    public KnowledgeTaskDispatcher(
            KnowledgeRepository repository,
            KnowledgeIngestionService ingestionService,
            @Qualifier("knowledgeTaskExecutor") ThreadPoolTaskExecutor executor
    ) {
        this.repository = repository;
        this.ingestionService = ingestionService;
        this.executor = executor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverPendingTasks() {
        int recovered = repository.requeueInterruptedTasks();
        if (recovered > 0) {
            LOGGER.info("恢复 {} 个中断的知识库任务", recovered);
        }
        dispatchQueuedTasks();
    }

    @Scheduled(fixedDelayString = "${app.knowledge.queue-poll-interval-ms:5000}")
    public void dispatchQueuedTasks() {
        repository.listQueuedTasks(DISPATCH_BATCH_SIZE).forEach(this::submit);
        repository.listCleanupTasks(DISPATCH_BATCH_SIZE).forEach(this::submitCleanup);
    }

    public boolean submitDocument(long documentId) {
        return repository.findLatestQueuedTask(documentId)
                .map(this::submit)
                .orElse(false);
    }

    public boolean submit(KnowledgeIngestionTask task) {
        if (!submittedJobIds.add(task.jobId())) {
            return false;
        }
        try {
            executor.execute(() -> run(task));
            return true;
        }
        catch (TaskRejectedException error) {
            submittedJobIds.remove(task.jobId());
            LOGGER.warn(
                    "知识库任务执行队列已满，任务将由后续扫描重试: jobId={}, documentId={}",
                    task.jobId(),
                    task.documentId()
            );
            return false;
        }
    }

    public boolean submitCleanup(KnowledgeCleanupTask task) {
        if (!submittedJobIds.add(task.jobId())) {
            return false;
        }
        try {
            executor.execute(() -> runCleanup(task));
            return true;
        }
        catch (TaskRejectedException error) {
            submittedJobIds.remove(task.jobId());
            LOGGER.warn(
                    "知识向量清理队列已满，任务将由后续扫描重试: jobId={}, documentId={}",
                    task.jobId(),
                    task.documentId()
            );
            return false;
        }
    }

    private void run(KnowledgeIngestionTask task) {
        try {
            ingestionService.ingest(task);
        }
        finally {
            submittedJobIds.remove(task.jobId());
        }
    }

    private void runCleanup(KnowledgeCleanupTask task) {
        try {
            ingestionService.cleanup(task);
        }
        finally {
            submittedJobIds.remove(task.jobId());
        }
    }
}
