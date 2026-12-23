package com.example.lesson01.knowledge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class KnowledgeConsistencyReconciler {
    private static final Logger LOGGER = LoggerFactory.getLogger(KnowledgeConsistencyReconciler.class);
    private static final int RECONCILIATION_BATCH_SIZE = 100;

    private final KnowledgeRepository repository;
    private final KnowledgeVectorIndex vectorIndex;
    private final KnowledgeTaskDispatcher taskDispatcher;
    private final KnowledgeFileStorage fileStorage;
    private final AtomicLong lastDocumentId = new AtomicLong();

    public KnowledgeConsistencyReconciler(
            KnowledgeRepository repository,
            KnowledgeVectorIndex vectorIndex,
            KnowledgeTaskDispatcher taskDispatcher,
            KnowledgeFileStorage fileStorage
    ) {
        this.repository = repository;
        this.vectorIndex = vectorIndex;
        this.taskDispatcher = taskDispatcher;
        this.fileStorage = fileStorage;
    }

    @Scheduled(
            initialDelayString = "${app.knowledge.reconcile-initial-delay-ms:60000}",
            fixedDelayString = "${app.knowledge.reconcile-interval-ms:300000}"
    )
    public void reconcile() {
        List<KnowledgeDocument> documents = repository.listReadyDocumentsAfterId(
                lastDocumentId.get(),
                RECONCILIATION_BATCH_SIZE
        );
        if (documents.isEmpty()) {
            lastDocumentId.set(0);
            reconcileOrphanFiles();
            return;
        }

        for (KnowledgeDocument document : documents) {
            lastDocumentId.set(document.id());
            reconcile(document);
        }
    }

    private void reconcileOrphanFiles() {
        Set<Path> referencedPaths = repository.listStoragePaths();
        Instant cutoff = Instant.now().minus(1, ChronoUnit.HOURS);
        for (Path path : fileStorage.listStoredFilesOlderThan(cutoff)) {
            if (referencedPaths.contains(path)) {
                continue;
            }
            try {
                fileStorage.delete(path);
                LOGGER.warn("知识库对账已删除孤儿文件: {}", path);
            }
            catch (RuntimeException error) {
                LOGGER.warn("知识库孤儿文件清理失败 path={}: {}", path, error.getMessage());
            }
        }
    }

    private void reconcile(KnowledgeDocument document) {
        if (!Files.isRegularFile(document.storagePath())) {
            repository.markReconciliationFailed(document.id(), "知识文档原文件不存在，无法恢复索引");
            LOGGER.warn("知识库对账发现原文件缺失: documentId={}, path={}", document.id(), document.storagePath());
            return;
        }

        List<String> vectorIds = repository.listVectorIds(document.id());
        try {
            Set<String> existingIds = vectorIndex.existingIds(vectorIds);
            if (vectorIds.isEmpty() || !existingIds.containsAll(vectorIds)) {
                KnowledgeIngestionTask task = repository.queueReindex(document.id());
                taskDispatcher.submit(task);
                LOGGER.warn(
                        "知识库对账发现向量缺失并已重新排队: documentId={}, expected={}, existing={}",
                        document.id(),
                        vectorIds.size(),
                        existingIds.size()
                );
            }
        }
        catch (RuntimeException error) {
            LOGGER.warn("知识库 Qdrant 对账失败 documentId={}: {}", document.id(), error.getMessage());
        }
    }
}
