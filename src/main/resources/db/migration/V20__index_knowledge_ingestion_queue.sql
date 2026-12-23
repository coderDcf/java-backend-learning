CREATE INDEX idx_ingestion_status_created
    ON knowledge_ingestion_job (status, created_at, id);
