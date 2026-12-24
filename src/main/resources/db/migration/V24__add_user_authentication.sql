CREATE TABLE app_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(80) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    role VARCHAR(30) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_app_user_username UNIQUE (username),
    CONSTRAINT ck_app_user_role CHECK (role IN ('ADMIN', 'USER'))
);

ALTER TABLE conversation
    ADD COLUMN user_id BIGINT;

ALTER TABLE conversation
    ADD CONSTRAINT fk_conversation_user
        FOREIGN KEY (user_id) REFERENCES app_user (id);

CREATE INDEX idx_conversation_user_agent_updated
    ON conversation (user_id, agent_id, updated_at);
