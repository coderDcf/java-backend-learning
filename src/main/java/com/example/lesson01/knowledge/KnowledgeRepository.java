package com.example.lesson01.knowledge;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Repository
public class KnowledgeRepository {
    private final JdbcTemplate jdbcTemplate;

    public KnowledgeRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<KnowledgeBaseSummary> listBases() {
        return jdbcTemplate.query(
                """
                SELECT kb.id, kb.slug, kb.name, kb.description, kb.created_at, kb.updated_at,
                       COUNT(kd.id) AS document_count,
                       SUM(CASE WHEN kd.status = 'READY' THEN 1 ELSE 0 END) AS ready_count,
                       SUM(CASE WHEN kd.status IN ('QUEUED', 'PROCESSING') THEN 1 ELSE 0 END) AS processing_count
                FROM knowledge_base kb
                LEFT JOIN knowledge_document kd ON kd.knowledge_base_id = kb.id
                WHERE kb.active = TRUE
                GROUP BY kb.id, kb.slug, kb.name, kb.description, kb.created_at, kb.updated_at
                ORDER BY kb.created_at, kb.id
                """,
                (resultSet, rowNumber) -> new KnowledgeBaseSummary(
                        resultSet.getLong("id"),
                        resultSet.getString("slug"),
                        resultSet.getString("name"),
                        resultSet.getString("description"),
                        resultSet.getInt("document_count"),
                        resultSet.getInt("ready_count"),
                        resultSet.getInt("processing_count"),
                        toLocalDateTime(resultSet.getTimestamp("created_at")),
                        toLocalDateTime(resultSet.getTimestamp("updated_at"))
                )
        );
    }

    public KnowledgeBaseSummary createBase(String name, String description) {
        String slug = createSlug(name);
        int suffix = 1;
        String candidate = slug;
        while (slugExists(candidate)) {
            candidate = slug + "-" + suffix++;
        }

        KeyHolder keyHolder = new GeneratedKeyHolder();
        String finalSlug = candidate;
        jdbcTemplate.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO knowledge_base (slug, name, description) VALUES (?, ?, ?)",
                    new String[]{"id"}
            );
            statement.setString(1, finalSlug);
            statement.setString(2, name.strip());
            statement.setString(3, normalizeNullable(description));
            return statement;
        }, keyHolder);
        long id = requiredKey(keyHolder);
        return listBases().stream()
                .filter(base -> base.id() == id)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("知识库创建后无法读取"));
    }

    public boolean baseExists(long knowledgeBaseId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM knowledge_base WHERE id = ? AND active = TRUE",
                Integer.class,
                knowledgeBaseId
        );
        return count != null && count > 0;
    }

    public long defaultBaseId() {
        List<Long> ids = jdbcTemplate.query(
                "SELECT id FROM knowledge_base WHERE slug = 'league-of-legends' AND active = TRUE",
                (resultSet, rowNumber) -> resultSet.getLong("id")
        );
        if (ids.isEmpty()) {
            throw new IllegalStateException("未找到默认英雄联盟知识库");
        }
        return ids.getFirst();
    }

    public List<KnowledgeDocumentSummary> listDocuments(long knowledgeBaseId) {
        return jdbcTemplate.query(
                """
                SELECT kd.id, kd.knowledge_base_id, kd.file_name, kd.content_type,
                       kd.size_bytes, kd.status, kd.chunk_count, kd.error_message,
                       kd.indexed_at, kd.created_at, kd.updated_at,
                       COALESCE((
                           SELECT kij.progress FROM knowledge_ingestion_job kij
                           WHERE kij.document_id = kd.id
                           ORDER BY kij.id DESC LIMIT 1
                       ), 0) AS progress
                FROM knowledge_document kd
                WHERE kd.knowledge_base_id = ?
                ORDER BY kd.created_at DESC, kd.id DESC
                """,
                (resultSet, rowNumber) -> new KnowledgeDocumentSummary(
                        resultSet.getLong("id"),
                        resultSet.getLong("knowledge_base_id"),
                        resultSet.getString("file_name"),
                        resultSet.getString("content_type"),
                        resultSet.getLong("size_bytes"),
                        resultSet.getString("status"),
                        resultSet.getInt("chunk_count"),
                        resultSet.getInt("progress"),
                        resultSet.getString("error_message"),
                        toLocalDateTime(resultSet.getTimestamp("indexed_at")),
                        toLocalDateTime(resultSet.getTimestamp("created_at")),
                        toLocalDateTime(resultSet.getTimestamp("updated_at"))
                ),
                knowledgeBaseId
        );
    }

    public Optional<KnowledgeDocument> findDocument(long documentId) {
        return jdbcTemplate.query(
                """
                SELECT id, knowledge_base_id, file_name, content_type, storage_path, status
                FROM knowledge_document WHERE id = ?
                """,
                (resultSet, rowNumber) -> new KnowledgeDocument(
                        resultSet.getLong("id"),
                        resultSet.getLong("knowledge_base_id"),
                        resultSet.getString("file_name"),
                        resultSet.getString("content_type"),
                        Path.of(resultSet.getString("storage_path")),
                        resultSet.getString("status")
                ),
                documentId
        ).stream().findFirst();
    }

    public boolean checksumExists(long knowledgeBaseId, String checksum) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM knowledge_document WHERE knowledge_base_id = ? AND checksum = ?",
                Integer.class,
                knowledgeBaseId,
                checksum
        );
        return count != null && count > 0;
    }

    public long insertDocument(
            long knowledgeBaseId,
            String fileName,
            String contentType,
            Path storagePath,
            String checksum,
            long sizeBytes
    ) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            var statement = connection.prepareStatement(
                    """
                    INSERT INTO knowledge_document (
                        knowledge_base_id, file_name, content_type, storage_path,
                        checksum, status, size_bytes
                    ) VALUES (?, ?, ?, ?, ?, 'QUEUED', ?)
                    """,
                    new String[]{"id"}
            );
            statement.setLong(1, knowledgeBaseId);
            statement.setString(2, fileName);
            statement.setString(3, contentType);
            statement.setString(4, storagePath.toString());
            statement.setString(5, checksum);
            statement.setLong(6, sizeBytes);
            return statement;
        }, keyHolder);
        long documentId = requiredKey(keyHolder);
        createJob(documentId);
        touchBase(knowledgeBaseId);
        return documentId;
    }

    public void createJob(long documentId) {
        jdbcTemplate.update(
                "INSERT INTO knowledge_ingestion_job (document_id, status, progress) VALUES (?, 'QUEUED', 0)",
                documentId
        );
    }

    public void markProcessing(long documentId, int progress) {
        jdbcTemplate.update(
                """
                UPDATE knowledge_document
                SET status = 'PROCESSING', error_message = NULL, updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                """,
                documentId
        );
        jdbcTemplate.update(
                """
                UPDATE knowledge_ingestion_job
                SET status = 'PROCESSING', progress = ?, started_at = CURRENT_TIMESTAMP(6),
                    updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                """,
                progress,
                latestJobId(documentId)
        );
    }

    public void updateProgress(long documentId, int progress) {
        jdbcTemplate.update(
                """
                UPDATE knowledge_ingestion_job
                SET progress = ?, updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                """,
                progress,
                latestJobId(documentId)
        );
    }

    @Transactional
    public void markReady(long documentId, List<KnowledgeChunkDraft> chunks) {
        deleteChunkRows(documentId);
        for (KnowledgeChunkDraft chunk : chunks) {
            jdbcTemplate.update(
                    """
                    INSERT INTO knowledge_chunk (
                        document_id, chunk_index, content, token_count, page_number,
                        section_title, vector_id, metadata_json
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, '{}')
                    """,
                    documentId,
                    chunk.index(),
                    chunk.content(),
                    chunk.tokenCount(),
                    chunk.pageNumber(),
                    chunk.sectionTitle(),
                    chunk.vectorId()
            );
        }
        jdbcTemplate.update(
                """
                UPDATE knowledge_document
                SET status = 'READY', chunk_count = ?, indexed_at = CURRENT_TIMESTAMP(6),
                    error_message = NULL, updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                """,
                chunks.size(),
                documentId
        );
        jdbcTemplate.update(
                """
                UPDATE knowledge_ingestion_job
                SET status = 'READY', progress = 100, completed_at = CURRENT_TIMESTAMP(6),
                    updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                """,
                latestJobId(documentId)
        );
    }

    public void markFailed(long documentId, String errorMessage) {
        String message = errorMessage == null ? "文档处理失败" : errorMessage;
        jdbcTemplate.update(
                """
                UPDATE knowledge_document
                SET status = 'FAILED', error_message = ?, updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                """,
                message,
                documentId
        );
        jdbcTemplate.update(
                """
                UPDATE knowledge_ingestion_job
                SET status = 'FAILED', error_message = ?, completed_at = CURRENT_TIMESTAMP(6),
                    updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                """,
                message,
                latestJobId(documentId)
        );
    }

    public List<String> listVectorIds(long documentId) {
        return jdbcTemplate.query(
                "SELECT vector_id FROM knowledge_chunk WHERE document_id = ? ORDER BY chunk_index",
                (resultSet, rowNumber) -> resultSet.getString("vector_id"),
                documentId
        );
    }

    public Optional<KnowledgeSearchResult> findSearchResult(
            String vectorId,
            String excerpt,
            double score
    ) {
        return jdbcTemplate.query(
                """
                SELECT kc.id AS chunk_id, kc.document_id, kd.file_name,
                       kc.page_number, kc.section_title
                FROM knowledge_chunk kc
                JOIN knowledge_document kd ON kd.id = kc.document_id
                WHERE kc.vector_id = ? AND kd.status = 'READY'
                """,
                (resultSet, rowNumber) -> new KnowledgeSearchResult(
                        resultSet.getLong("chunk_id"),
                        resultSet.getLong("document_id"),
                        resultSet.getString("file_name"),
                        resultSet.getObject("page_number", Integer.class),
                        resultSet.getString("section_title"),
                        excerpt,
                        score
                ),
                vectorId
        ).stream().findFirst();
    }

    public void saveCitations(long messageId, List<KnowledgeSearchResult> citations) {
        for (int index = 0; index < citations.size(); index++) {
            KnowledgeSearchResult citation = citations.get(index);
            jdbcTemplate.update(
                    """
                    INSERT INTO message_citation (
                        message_id, document_id, chunk_id, citation_order, score, excerpt
                    ) VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    messageId,
                    citation.documentId(),
                    citation.chunkId(),
                    index + 1,
                    citation.score(),
                    citation.excerpt()
            );
        }
    }

    @Transactional
    public void deleteDocumentRows(long documentId) {
        jdbcTemplate.update(
                "DELETE FROM message_citation WHERE chunk_id IN (SELECT id FROM knowledge_chunk WHERE document_id = ?)",
                documentId
        );
        jdbcTemplate.update("DELETE FROM knowledge_ingestion_job WHERE document_id = ?", documentId);
        jdbcTemplate.update("DELETE FROM knowledge_chunk WHERE document_id = ?", documentId);
        jdbcTemplate.update("DELETE FROM knowledge_document WHERE id = ?", documentId);
    }

    private void deleteChunkRows(long documentId) {
        jdbcTemplate.update(
                "DELETE FROM message_citation WHERE chunk_id IN (SELECT id FROM knowledge_chunk WHERE document_id = ?)",
                documentId
        );
        jdbcTemplate.update("DELETE FROM knowledge_chunk WHERE document_id = ?", documentId);
    }

    private boolean slugExists(String slug) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM knowledge_base WHERE slug = ?",
                Integer.class,
                slug
        );
        return count != null && count > 0;
    }

    private long latestJobId(long documentId) {
        List<Long> ids = jdbcTemplate.query(
                "SELECT id FROM knowledge_ingestion_job WHERE document_id = ? ORDER BY id DESC LIMIT 1",
                (resultSet, rowNumber) -> resultSet.getLong("id"),
                documentId
        );
        if (ids.isEmpty()) {
            throw new IllegalStateException("未找到文档处理任务: " + documentId);
        }
        return ids.getFirst();
    }

    private String createSlug(String name) {
        String normalized = name.strip().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\p{IsHan}]+", "-")
                .replaceAll("^-|-$", "");
        return normalized.isBlank() ? "knowledge-base" : normalized;
    }

    private String normalizeNullable(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private long requiredKey(KeyHolder keyHolder) {
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("数据库未返回新增记录 ID");
        }
        return key.longValue();
    }

    private void touchBase(long knowledgeBaseId) {
        jdbcTemplate.update(
                "UPDATE knowledge_base SET updated_at = CURRENT_TIMESTAMP(6) WHERE id = ?",
                knowledgeBaseId
        );
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
