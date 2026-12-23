package com.example.lesson01.knowledge;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeIngestionConsistencyTest {
    @Mock
    private KnowledgeRepository repository;

    @Mock
    private KnowledgeVectorIndex vectorIndex;

    @Test
    void shouldKeepNewVectorsWhenOldVectorCleanupFailsAfterDatabaseCommit() throws Exception {
        Path file = Files.createTempFile("knowledge-consistency-", ".txt");
        Files.writeString(file, "Spring Boot 使用依赖注入管理组件。数据库事务保证状态一致性。");
        KnowledgeIngestionTask task = new KnowledgeIngestionTask(31L, 41L);
        KnowledgeDocument document = document(task.documentId(), file);
        List<String> oldVectorIds = List.of("11111111-1111-1111-1111-111111111111");
        when(repository.claimProcessing(task, 10)).thenReturn(true);
        when(repository.findDocument(task.documentId())).thenReturn(Optional.of(document));
        when(repository.listVectorIds(task.documentId())).thenReturn(oldVectorIds);
        doThrow(new IllegalStateException("qdrant unavailable"))
                .when(vectorIndex).delete(oldVectorIds);

        try {
            service().ingest(task);

            verify(repository).commitReady(eq(task.jobId()), eq(task.documentId()), anyList(), eq(oldVectorIds));
            verify(repository).markCleanupRetry(
                    eq(task.jobId()),
                    eq("qdrant unavailable"),
                    any(LocalDateTime.class)
            );
            verify(repository, never()).markFailed(anyLong(), anyLong(), any(String.class));
        }
        finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldPersistRollbackWhenNewVectorCleanupAlsoFails() throws Exception {
        Path file = Files.createTempFile("knowledge-rollback-", ".txt");
        Files.writeString(file, "用于验证新向量回滚失败后的持久化补偿。");
        KnowledgeIngestionTask task = new KnowledgeIngestionTask(32L, 42L);
        KnowledgeDocument document = document(task.documentId(), file);
        when(repository.claimProcessing(task, 10)).thenReturn(true);
        when(repository.findDocument(task.documentId())).thenReturn(Optional.of(document));
        when(repository.listVectorIds(task.documentId())).thenReturn(List.of());
        doAnswer(invocation -> {
            throw new IllegalStateException("vector add failed");
        }).when(vectorIndex).add(eq(document), anyList());
        doThrow(new IllegalStateException("rollback failed")).when(vectorIndex).delete(anyList());
        ArgumentCaptor<List<String>> vectorIds = ArgumentCaptor.forClass(List.class);

        try {
            service().ingest(task);

            verify(repository).markRollbackPending(
                    eq(task.jobId()),
                    eq(task.documentId()),
                    vectorIds.capture(),
                    eq("vector add failed"),
                    any(LocalDateTime.class)
            );
            assertThat(vectorIds.getValue()).isNotEmpty();
            verify(repository, never()).markFailed(anyLong(), anyLong(), any(String.class));
        }
        finally {
            Files.deleteIfExists(file);
        }
    }

    private KnowledgeIngestionService service() {
        KnowledgeProperties properties = new KnowledgeProperties(
                false,
                "./target/test-knowledge",
                600,
                20,
                100,
                8,
                0.5,
                null,
                null,
                null
        );
        return new KnowledgeIngestionService(repository, vectorIndex, properties);
    }

    private KnowledgeDocument document(long documentId, Path file) {
        return new KnowledgeDocument(documentId, 1L, file.getFileName().toString(), "text/plain", file, "PROCESSING");
    }
}
