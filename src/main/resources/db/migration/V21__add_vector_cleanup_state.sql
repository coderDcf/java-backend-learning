ALTER TABLE knowledge_ingestion_job
    ADD COLUMN retry_count INT NOT NULL DEFAULT 0;

ALTER TABLE knowledge_ingestion_job
    ADD COLUMN next_retry_at TIMESTAMP(6);

CREATE TABLE knowledge_vector_cleanup (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    job_id BIGINT NOT NULL,
    vector_id VARCHAR(100) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_vector_cleanup_job_vector UNIQUE (job_id, vector_id),
    CONSTRAINT fk_vector_cleanup_job
        FOREIGN KEY (job_id) REFERENCES knowledge_ingestion_job (id) ON DELETE CASCADE
);

CREATE INDEX idx_ingestion_cleanup_retry
    ON knowledge_ingestion_job (status, next_retry_at, id);
