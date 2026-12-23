package com.example.lesson01.knowledge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

@Service
public class KnowledgeIngestionService {
    private static final Logger LOGGER = LoggerFactory.getLogger(KnowledgeIngestionService.class);

    private final KnowledgeRepository repository;
    private final KnowledgeVectorIndex vectorIndex;
    private final TokenTextSplitter splitter;

    public KnowledgeIngestionService(
            KnowledgeRepository repository,
            KnowledgeVectorIndex vectorIndex,
            KnowledgeProperties properties
    ) {
        this.repository = repository;
        this.vectorIndex = vectorIndex;
        this.splitter = TokenTextSplitter.builder()
                .withChunkSize(properties.chunkSize())
                .withMinChunkSizeChars(properties.minChunkSizeChars())
                .withMinChunkLengthToEmbed(10)
                .withMaxNumChunks(properties.maxNumChunks())
                .withKeepSeparator(true)
                .build();
    }

    public void ingest(KnowledgeIngestionTask task) {
        if (!repository.claimProcessing(task, 10)) {
            return;
        }
        long documentId = task.documentId();
        KnowledgeDocument document = repository.findDocument(documentId)
                .orElse(null);
        if (document == null) {
            return;
        }

        List<String> oldVectorIds = repository.listVectorIds(documentId);
        List<String> newVectorIds = new ArrayList<>();
        try {
            List<Document> sourceDocuments = new TikaDocumentReader(
                    new FileSystemResource(document.storagePath())
            ).get();
            List<Document> nonBlankDocuments = sourceDocuments.stream()
                    .filter(item -> item.getText() != null && !item.getText().isBlank())
                    .toList();
            if (nonBlankDocuments.isEmpty()) {
                throw new IllegalArgumentException("文档中没有可索引的文本内容");
            }

            repository.updateProgress(task.jobId(), 35);
            List<Document> splitDocuments = splitter.apply(nonBlankDocuments);
            List<KnowledgeChunkDraft> chunks = new ArrayList<>();
            for (int index = 0; index < splitDocuments.size(); index++) {
                Document splitDocument = splitDocuments.get(index);
                String content = splitDocument.getText() == null ? "" : splitDocument.getText().strip();
                if (content.isBlank()) {
                    continue;
                }
                String vectorId = deterministicVectorId(document, task.jobId(), chunks.size());
                newVectorIds.add(vectorId);
                chunks.add(new KnowledgeChunkDraft(
                        chunks.size(),
                        vectorId,
                        content,
                        estimateTokens(content),
                        integerMetadata(splitDocument.getMetadata(), "page_number", "pageNumber"),
                        stringMetadata(splitDocument.getMetadata(), "title", "section_title")
                ));
            }
            if (chunks.isEmpty()) {
                throw new IllegalArgumentException("文档分块后没有可索引内容");
            }

            repository.updateProgress(task.jobId(), 55);
            vectorIndex.add(document, chunks);
            repository.updateProgress(task.jobId(), 90);
            repository.commitReady(task.jobId(), documentId, chunks, oldVectorIds);
            if (!oldVectorIds.isEmpty()) {
                cleanup(new KnowledgeCleanupTask(
                        task.jobId(),
                        documentId,
                        oldVectorIds,
                        0,
                        "CLEANUP_PENDING"
                ));
            }
        }
        catch (Exception error) {
            LOGGER.warn("知识文档处理失败 documentId={}: {}", documentId, error.getMessage());
            try {
                vectorIndex.delete(newVectorIds);
            }
            catch (Exception cleanupError) {
                LOGGER.warn("清理失败向量异常 documentId={}: {}", documentId, cleanupError.getMessage());
                repository.markRollbackPending(
                        task.jobId(),
                        documentId,
                        newVectorIds,
                        readableMessage(error),
                        LocalDateTime.now().plusSeconds(retryDelaySeconds(0))
                );
                return;
            }
            repository.markFailed(task.jobId(), documentId, readableMessage(error));
        }
    }

    public void cleanup(KnowledgeCleanupTask task) {
        try {
            vectorIndex.delete(task.vectorIds());
            repository.markCleanupCompleted(task);
        }
        catch (Exception error) {
            long delaySeconds = retryDelaySeconds(task.retryCount());
            repository.markCleanupRetry(
                    task.jobId(),
                    cleanupMessage(error),
                    LocalDateTime.now().plusSeconds(delaySeconds)
            );
            LOGGER.warn(
                    "知识向量清理失败，将在 {} 秒后重试 jobId={}, documentId={}: {}",
                    delaySeconds,
                    task.jobId(),
                    task.documentId(),
                    error.getMessage()
            );
        }
    }

    private String deterministicVectorId(KnowledgeDocument document, long jobId, int chunkIndex) {
        String key = document.storagePath() + ":job:" + jobId + ":chunk:" + chunkIndex;
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private long retryDelaySeconds(int retryCount) {
        int exponent = Math.min(Math.max(retryCount, 0), 10);
        return Math.min(3600L, 5L * (1L << exponent));
    }

    private String cleanupMessage(Exception error) {
        String message = error.getMessage();
        String readable = message == null || message.isBlank() ? "清理旧向量失败" : message;
        return readable.length() > 900 ? readable.substring(0, 900) : readable;
    }

    private int estimateTokens(String content) {
        return Math.max(1, content.codePointCount(0, content.length()) / 2);
    }

    private Integer integerMetadata(Map<String, Object> metadata, String... keys) {
        for (String key : keys) {
            Object value = metadata.get(key);
            if (value instanceof Number number) {
                return number.intValue();
            }
            if (value != null) {
                try {
                    return Integer.valueOf(value.toString());
                }
                catch (NumberFormatException ignored) {
                    // Try the next known metadata key.
                }
            }
        }
        return null;
    }

    private String stringMetadata(Map<String, Object> metadata, String... keys) {
        for (String key : keys) {
            Object value = metadata.get(key);
            if (value != null && !value.toString().isBlank()) {
                return value.toString();
            }
        }
        return null;
    }

    private String readableMessage(Exception error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) {
            return "文档解析或向量化失败";
        }
        return message.length() > 900 ? message.substring(0, 900) : message;
    }
}
