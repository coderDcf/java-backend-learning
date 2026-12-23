package com.example.lesson01.knowledge;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.FileSystemResource;

import java.nio.file.Path;
import java.nio.file.Files;
import java.util.List;

@Service
public class KnowledgeService {
    private final KnowledgeRepository repository;
    private final KnowledgeFileStorage fileStorage;
    private final KnowledgeTaskDispatcher taskDispatcher;
    private final KnowledgeVectorIndex vectorIndex;
    private final KnowledgeProperties properties;

    public KnowledgeService(
            KnowledgeRepository repository,
            KnowledgeFileStorage fileStorage,
            KnowledgeTaskDispatcher taskDispatcher,
            KnowledgeVectorIndex vectorIndex,
            KnowledgeProperties properties
    ) {
        this.repository = repository;
        this.fileStorage = fileStorage;
        this.taskDispatcher = taskDispatcher;
        this.vectorIndex = vectorIndex;
        this.properties = properties;
    }

    public List<KnowledgeBaseSummary> listBases() {
        return repository.listBases();
    }

    public KnowledgeBaseSummary createBase(CreateKnowledgeBaseRequest request) {
        return repository.createBase(request.name(), request.description());
    }

    public List<KnowledgeDocumentSummary> listDocuments(long knowledgeBaseId) {
        requireBase(knowledgeBaseId);
        return repository.listDocuments(knowledgeBaseId);
    }

    public KnowledgeDocumentSummary upload(long knowledgeBaseId, MultipartFile file) {
        requireBase(knowledgeBaseId);
        KnowledgeFileStorage.UploadCandidate candidate = fileStorage.inspect(file);
        if (repository.checksumExists(knowledgeBaseId, candidate.checksum())) {
            throw new IllegalArgumentException("该文档已经上传到当前知识库");
        }

        Path path = fileStorage.store(knowledgeBaseId, file, candidate);
        long documentId;
        try {
            documentId = repository.insertDocument(
                    knowledgeBaseId,
                    candidate.fileName(),
                    candidate.contentType(),
                    path,
                    candidate.checksum(),
                    candidate.sizeBytes()
            );
        }
        catch (RuntimeException error) {
            fileStorage.delete(path);
            throw error;
        }
        taskDispatcher.submitDocument(documentId);
        return findSummary(knowledgeBaseId, documentId);
    }

    public KnowledgeDocumentSummary reindex(long knowledgeBaseId, long documentId) {
        KnowledgeDocument document = requireOwnedDocument(knowledgeBaseId, documentId);
        if ("QUEUED".equals(document.status()) || "PROCESSING".equals(document.status())) {
            throw new IllegalStateException("知识文档正在处理中");
        }
        KnowledgeIngestionTask task = repository.queueReindex(documentId);
        taskDispatcher.submit(task);
        return findSummary(knowledgeBaseId, documentId);
    }

    public void deleteDocument(long knowledgeBaseId, long documentId) {
        KnowledgeDocument document = requireOwnedDocument(knowledgeBaseId, documentId);
        List<String> vectorIds = java.util.stream.Stream.concat(
                        repository.listVectorIds(documentId).stream(),
                        repository.listPendingCleanupVectorIds(documentId).stream()
                )
                .distinct()
                .toList();
        vectorIndex.delete(vectorIds);
        repository.deleteDocumentRows(documentId);
        fileStorage.delete(document.storagePath());
    }

    public KnowledgeDocument getDocumentFile(long knowledgeBaseId, long documentId) {
        KnowledgeDocument document = requireOwnedDocument(knowledgeBaseId, documentId);
        if (!Files.isRegularFile(document.storagePath())) {
            throw new IllegalStateException("知识文档原文件不存在");
        }
        return document;
    }

    public String getDocumentPreviewText(long knowledgeBaseId, long documentId) {
        KnowledgeDocument document = getDocumentFile(knowledgeBaseId, documentId);
        if (!document.fileName().toLowerCase(java.util.Locale.ROOT).endsWith(".docx")) {
            throw new IllegalArgumentException("该文档不需要提取文本预览");
        }
        return new TikaDocumentReader(new FileSystemResource(document.storagePath())).get().stream()
                .map(Document::getText)
                .filter(text -> text != null && !text.isBlank())
                .map(String::strip)
                .collect(java.util.stream.Collectors.joining("\n\n"));
    }

    public List<KnowledgeSearchResult> search(long knowledgeBaseId, KnowledgeSearchRequest request) {
        requireBase(knowledgeBaseId);
        int topK = request.topK() == null ? properties.topK() : request.topK();
        double threshold = request.similarityThreshold() == null
                ? properties.similarityThreshold()
                : request.similarityThreshold();
        return vectorIndex.search(knowledgeBaseId, request.query().strip(), topK, threshold).stream()
                .map(match -> repository.findSearchResult(
                        match.vectorId(),
                        match.content(),
                        match.score()
                ).orElse(null))
                .filter(result -> result != null)
                .toList();
    }

    public List<KnowledgeSearchResult> searchBound(List<Long> knowledgeBaseIds, String query) {
        if (knowledgeBaseIds == null || knowledgeBaseIds.isEmpty()) {
            return List.of();
        }
        return knowledgeBaseIds.stream()
                .distinct()
                .filter(knowledgeBaseId -> repository.listDocuments(knowledgeBaseId).stream()
                        .anyMatch(document -> "READY".equals(document.status())))
                .flatMap(knowledgeBaseId -> search(
                        knowledgeBaseId,
                        new KnowledgeSearchRequest(
                                query,
                                properties.topK(),
                                properties.similarityThreshold()
                        )
                ).stream())
                .sorted(java.util.Comparator.comparingDouble(KnowledgeSearchResult::score).reversed())
                .limit(properties.topK())
                .toList();
    }

    public void saveCitations(long messageId, List<KnowledgeSearchResult> citations) {
        if (!citations.isEmpty()) {
            repository.saveCitations(messageId, citations);
        }
    }

    private KnowledgeDocument requireOwnedDocument(long knowledgeBaseId, long documentId) {
        KnowledgeDocument document = repository.findDocument(documentId)
                .orElseThrow(() -> new IllegalArgumentException("知识文档不存在: " + documentId));
        if (document.knowledgeBaseId() != knowledgeBaseId) {
            throw new IllegalArgumentException("知识文档不属于当前知识库");
        }
        return document;
    }

    private void requireBase(long knowledgeBaseId) {
        if (!repository.baseExists(knowledgeBaseId)) {
            throw new IllegalArgumentException("知识库不存在: " + knowledgeBaseId);
        }
    }

    private KnowledgeDocumentSummary findSummary(long knowledgeBaseId, long documentId) {
        return repository.listDocuments(knowledgeBaseId).stream()
                .filter(document -> document.id() == documentId)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("知识文档保存后无法读取"));
    }
}
