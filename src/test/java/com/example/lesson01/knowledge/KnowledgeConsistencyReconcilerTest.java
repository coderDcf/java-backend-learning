package com.example.lesson01.knowledge;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeConsistencyReconcilerTest {
    @Mock
    private KnowledgeRepository repository;

    @Mock
    private KnowledgeVectorIndex vectorIndex;

    @Mock
    private KnowledgeTaskDispatcher dispatcher;

    @Mock
    private KnowledgeFileStorage fileStorage;

    @Test
    void shouldRequeueReadyDocumentWhenReferencedVectorIsMissing() throws Exception {
        Path file = Files.createTempFile("knowledge-reconcile-", ".txt");
        KnowledgeDocument document = document(51L, file);
        KnowledgeIngestionTask task = new KnowledgeIngestionTask(61L, document.id());
        List<String> vectorIds = List.of(
                "11111111-1111-1111-1111-111111111111",
                "22222222-2222-2222-2222-222222222222"
        );
        when(repository.listReadyDocumentsAfterId(0L, 100)).thenReturn(List.of(document));
        when(repository.listVectorIds(document.id())).thenReturn(vectorIds);
        when(vectorIndex.existingIds(vectorIds)).thenReturn(Set.of(vectorIds.getFirst()));
        when(repository.queueReindex(document.id())).thenReturn(task);

        try {
            new KnowledgeConsistencyReconciler(repository, vectorIndex, dispatcher, fileStorage).reconcile();
            verify(repository).queueReindex(document.id());
            verify(dispatcher).submit(task);
        }
        finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void shouldMarkReadyDocumentFailedWhenSourceFileIsMissing() {
        KnowledgeDocument document = document(52L, Path.of("target/missing-knowledge-file.txt"));
        when(repository.listReadyDocumentsAfterId(0L, 100)).thenReturn(List.of(document));

        new KnowledgeConsistencyReconciler(repository, vectorIndex, dispatcher, fileStorage).reconcile();

        verify(repository).markReconciliationFailed(document.id(), "知识文档原文件不存在，无法恢复索引");
    }

    @Test
    void shouldKeepOldFileThatIsNoLongerReferencedByDatabase() {
        Path orphan = Path.of("target/orphan-knowledge-file.txt").toAbsolutePath().normalize();
        when(repository.listReadyDocumentsAfterId(0L, 100)).thenReturn(List.of());
        when(repository.listStoragePaths()).thenReturn(Set.of());
        when(fileStorage.listStoredFilesOlderThan(any(Instant.class))).thenReturn(List.of(orphan));

        new KnowledgeConsistencyReconciler(repository, vectorIndex, dispatcher, fileStorage).reconcile();

        verify(fileStorage, never()).delete(any(Path.class));
    }

    private KnowledgeDocument document(long id, Path path) {
        return new KnowledgeDocument(id, 1L, path.getFileName().toString(), "text/plain", path, "READY");
    }
}
