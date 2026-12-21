ALTER TABLE knowledge_base
    ADD COLUMN slug VARCHAR(120);

ALTER TABLE knowledge_base
    ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;

CREATE UNIQUE INDEX uk_knowledge_base_slug
    ON knowledge_base (slug);

ALTER TABLE knowledge_document
    ADD COLUMN size_bytes BIGINT;

ALTER TABLE knowledge_document
    ADD COLUMN chunk_count INT NOT NULL DEFAULT 0;

ALTER TABLE knowledge_document
    ADD COLUMN indexed_at TIMESTAMP(6);

CREATE UNIQUE INDEX uk_knowledge_document_checksum
    ON knowledge_document (knowledge_base_id, checksum);

CREATE TABLE knowledge_chunk (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    document_id BIGINT NOT NULL,
    chunk_index INT NOT NULL,
    content LONGTEXT NOT NULL,
    token_count INT,
    page_number INT,
    section_title VARCHAR(500),
    vector_id VARCHAR(100) NOT NULL,
    metadata_json LONGTEXT,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_knowledge_chunk_index UNIQUE (document_id, chunk_index),
    CONSTRAINT uk_knowledge_chunk_vector UNIQUE (vector_id),
    CONSTRAINT fk_chunk_document FOREIGN KEY (document_id) REFERENCES knowledge_document (id)
);

CREATE INDEX idx_knowledge_chunk_document
    ON knowledge_chunk (document_id);

CREATE TABLE knowledge_ingestion_job (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    document_id BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL,
    progress INT NOT NULL DEFAULT 0,
    error_message VARCHAR(1000),
    started_at TIMESTAMP(6),
    completed_at TIMESTAMP(6),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_ingestion_document FOREIGN KEY (document_id) REFERENCES knowledge_document (id)
);

CREATE INDEX idx_ingestion_document_created
    ON knowledge_ingestion_job (document_id, created_at);

CREATE TABLE message_citation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    message_id BIGINT NOT NULL,
    document_id BIGINT NOT NULL,
    chunk_id BIGINT NOT NULL,
    citation_order INT NOT NULL,
    score DOUBLE,
    excerpt LONGTEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_citation_message FOREIGN KEY (message_id) REFERENCES chat_message (id),
    CONSTRAINT fk_citation_document FOREIGN KEY (document_id) REFERENCES knowledge_document (id),
    CONSTRAINT fk_citation_chunk FOREIGN KEY (chunk_id) REFERENCES knowledge_chunk (id)
);

CREATE INDEX idx_citation_message_order
    ON message_citation (message_id, citation_order);

INSERT INTO knowledge_base (slug, name, description)
VALUES (
    'league-of-legends',
    '英雄联盟知识库',
    '用于存放英雄背景、基础玩法、游戏术语和入门攻略'
);
