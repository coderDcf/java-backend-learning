package com.example.lesson01.knowledge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.core.io.FileSystemResource;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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

    @Async("knowledgeTaskExecutor")
    public void ingestAsync(long documentId) {
        KnowledgeDocument document = repository.findDocument(documentId)
                .orElse(null);
        if (document == null) {
            return;
        }

        List<String> oldVectorIds = repository.listVectorIds(documentId);
        List<String> newVectorIds = new ArrayList<>();
        try {
            repository.markProcessing(documentId, 10);
            List<Document> sourceDocuments = new TikaDocumentReader(
                    new FileSystemResource(document.storagePath())
            ).get();
            List<Document> nonBlankDocuments = sourceDocuments.stream()
                    .filter(item -> item.getText() != null && !item.getText().isBlank())
                    .toList();
            if (nonBlankDocuments.isEmpty()) {
                throw new IllegalArgumentException("文档中没有可索引的文本内容");
            }

            repository.updateProgress(documentId, 35);
            List<Document> splitDocuments = splitter.apply(nonBlankDocuments);
            List<KnowledgeChunkDraft> chunks = new ArrayList<>();
            for (int index = 0; index < splitDocuments.size(); index++) {
                Document splitDocument = splitDocuments.get(index);
                String content = splitDocument.getText() == null ? "" : splitDocument.getText().strip();
                if (content.isBlank()) {
                    continue;
                }
                String vectorId = UUID.randomUUID().toString();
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

            repository.updateProgress(documentId, 55);
            vectorIndex.add(document, chunks);
            repository.updateProgress(documentId, 90);
            repository.markReady(documentId, chunks);
            vectorIndex.delete(oldVectorIds);
        }
        catch (Exception error) {
            LOGGER.warn("知识文档处理失败 documentId={}: {}", documentId, error.getMessage());
            try {
                vectorIndex.delete(newVectorIds);
            }
            catch (Exception cleanupError) {
                LOGGER.warn("清理失败向量异常 documentId={}: {}", documentId, cleanupError.getMessage());
            }
            repository.markFailed(documentId, readableMessage(error));
        }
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
