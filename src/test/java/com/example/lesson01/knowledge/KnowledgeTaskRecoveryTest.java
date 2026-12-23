package com.example.lesson01.knowledge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "app.knowledge.queue-poll-interval-ms=3600000")
class KnowledgeTaskRecoveryTest {
    @Autowired
    private KnowledgeRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldPersistCleanupStateUntilOldVectorsAreDeleted() throws Exception {
        Path file = Files.createTempFile("knowledge-cleanup-state-", ".txt");
        Files.writeString(file, "用于验证旧向量清理状态。");
        long documentId = repository.insertDocument(
                1L,
                "cleanup-state.txt",
                "text/plain",
                file,
                UUID.randomUUID().toString(),
                Files.size(file)
        );
        KnowledgeIngestionTask task = repository.findLatestQueuedTask(documentId).orElseThrow();
        String newVectorId = "33333333-3333-3333-3333-333333333333";
        String oldVectorId = "44444444-4444-4444-4444-444444444444";

        try {
            assertThat(repository.claimProcessing(task, 10)).isTrue();
            repository.commitReady(
                    task.jobId(),
                    documentId,
                    List.of(new KnowledgeChunkDraft(0, newVectorId, "新内容", 2, null, null)),
                    List.of(oldVectorId)
            );

            assertThat(status("knowledge_document", "id", documentId)).isEqualTo("READY");
            assertThat(status("knowledge_ingestion_job", "id", task.jobId())).isEqualTo("CLEANUP_PENDING");
            KnowledgeCleanupTask cleanup = repository.listCleanupTasks(10).getFirst();
            assertThat(cleanup.vectorIds()).containsExactly(oldVectorId);
            assertThat(repository.listPendingCleanupVectorIds(documentId)).containsExactly(oldVectorId);

            repository.markCleanupRetry(
                    task.jobId(),
                    "qdrant unavailable",
                    LocalDateTime.now().minusSeconds(1)
            );
            assertThat(repository.listCleanupTasks(10).getFirst().retryCount()).isEqualTo(1);

            repository.markCleanupCompleted(cleanup);
            assertThat(status("knowledge_ingestion_job", "id", task.jobId())).isEqualTo("READY");
            assertThat(repository.listCleanupTasks(10)).isEmpty();
            assertThat(repository.listPendingCleanupVectorIds(documentId)).isEmpty();
        }
        finally {
            repository.deleteDocumentRows(documentId);
            Files.deleteIfExists(file);
        }
    }

    @Test
    void shouldRequeueInterruptedTaskAndAllowItToBeClaimedAgain() throws Exception {
        Path file = Files.createTempFile("knowledge-recovery-", ".txt");
        Files.writeString(file, "用于验证知识库任务恢复。");
        long documentId = repository.insertDocument(
                1L,
                "recovery.txt",
                "text/plain",
                file,
                UUID.randomUUID().toString(),
                Files.size(file)
        );
        KnowledgeIngestionTask task = repository.findLatestQueuedTask(documentId).orElseThrow();

        try {
            assertThat(repository.claimProcessing(task, 10)).isTrue();
            assertThat(repository.claimProcessing(task, 10)).isFalse();
            assertThat(status("knowledge_document", "id", documentId)).isEqualTo("PROCESSING");
            assertThat(status("knowledge_ingestion_job", "id", task.jobId())).isEqualTo("PROCESSING");

            assertThat(repository.requeueInterruptedTasks()).isEqualTo(1);
            assertThat(status("knowledge_document", "id", documentId)).isEqualTo("QUEUED");
            assertThat(status("knowledge_ingestion_job", "id", task.jobId())).isEqualTo("QUEUED");
            assertThat(repository.listQueuedTasks(10)).contains(task);
            assertThat(repository.claimProcessing(task, 10)).isTrue();
        }
        finally {
            repository.deleteDocumentRows(documentId);
            Files.deleteIfExists(file);
        }
    }

    private String status(String table, String idColumn, long id) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM " + table + " WHERE " + idColumn + " = ?",
                String.class,
                id
        );
    }
}
