package com.example.lesson01.knowledge;

import com.example.lesson01.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@RestController
@RequestMapping("/api/knowledge-bases")
public class KnowledgeController {
    private final KnowledgeService knowledgeService;

    public KnowledgeController(KnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @GetMapping
    public ApiResponse<List<KnowledgeBaseSummary>> listBases() {
        return ApiResponse.success(HttpStatus.OK, "查询成功", knowledgeService.listBases());
    }

    @PostMapping
    public ApiResponse<KnowledgeBaseSummary> createBase(
            @Valid @RequestBody CreateKnowledgeBaseRequest request
    ) {
        return ApiResponse.success(HttpStatus.CREATED, "知识库已创建", knowledgeService.createBase(request));
    }

    @GetMapping("/{knowledgeBaseId}/documents")
    public ApiResponse<List<KnowledgeDocumentSummary>> listDocuments(
            @PathVariable long knowledgeBaseId
    ) {
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                knowledgeService.listDocuments(knowledgeBaseId)
        );
    }

    @PostMapping(
            value = "/{knowledgeBaseId}/documents",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ApiResponse<KnowledgeDocumentSummary> upload(
            @PathVariable long knowledgeBaseId,
            @RequestPart("file") MultipartFile file
    ) {
        return ApiResponse.success(
                HttpStatus.ACCEPTED,
                "文档已进入处理队列",
                knowledgeService.upload(knowledgeBaseId, file)
        );
    }

    @GetMapping("/{knowledgeBaseId}/documents/{documentId}/content")
    public ResponseEntity<Resource> content(
            @PathVariable long knowledgeBaseId,
            @PathVariable long documentId
    ) {
        KnowledgeDocument document = knowledgeService.getDocumentFile(knowledgeBaseId, documentId);
        FileSystemResource resource = new FileSystemResource(document.storagePath());
        ContentDisposition disposition = ContentDisposition.inline()
                .filename(document.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(previewMediaType(document.fileName()))
                .contentLength(document.storagePath().toFile().length())
                .body(resource);
    }

    @GetMapping(
            value = "/{knowledgeBaseId}/documents/{documentId}/preview-text",
            produces = MediaType.TEXT_PLAIN_VALUE
    )
    public ResponseEntity<String> previewText(
            @PathVariable long knowledgeBaseId,
            @PathVariable long documentId
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8))
                .body(knowledgeService.getDocumentPreviewText(knowledgeBaseId, documentId));
    }

    @PostMapping("/{knowledgeBaseId}/documents/{documentId}/reindex")
    public ApiResponse<KnowledgeDocumentSummary> reindex(
            @PathVariable long knowledgeBaseId,
            @PathVariable long documentId
    ) {
        return ApiResponse.success(
                HttpStatus.ACCEPTED,
                "文档已进入重新索引队列",
                knowledgeService.reindex(knowledgeBaseId, documentId)
        );
    }

    @DeleteMapping("/{knowledgeBaseId}/documents/{documentId}")
    public ApiResponse<Void> deleteDocument(
            @PathVariable long knowledgeBaseId,
            @PathVariable long documentId
    ) {
        knowledgeService.deleteDocument(knowledgeBaseId, documentId);
        return ApiResponse.success(HttpStatus.OK, "文档已删除");
    }

    @PostMapping("/{knowledgeBaseId}/search")
    public ApiResponse<List<KnowledgeSearchResult>> search(
            @PathVariable long knowledgeBaseId,
            @Valid @RequestBody KnowledgeSearchRequest request
    ) {
        return ApiResponse.success(
                HttpStatus.OK,
                "检索完成",
                knowledgeService.search(knowledgeBaseId, request)
        );
    }

    private MediaType previewMediaType(String fileName) {
        String normalized = fileName.toLowerCase(Locale.ROOT);
        if (normalized.endsWith(".pdf")) {
            return MediaType.APPLICATION_PDF;
        }
        if (normalized.endsWith(".md") || normalized.endsWith(".markdown")) {
            return new MediaType("text", "markdown", StandardCharsets.UTF_8);
        }
        if (normalized.endsWith(".docx")) {
            return MediaType.parseMediaType(
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            );
        }
        return new MediaType("text", "plain", StandardCharsets.UTF_8);
    }
}
