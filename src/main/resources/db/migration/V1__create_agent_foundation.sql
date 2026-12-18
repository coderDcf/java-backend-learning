CREATE TABLE agent_config (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    slug VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    system_prompt LONGTEXT NOT NULL,
    model_name VARCHAR(120) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

CREATE TABLE conversation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    agent_id BIGINT NOT NULL,
    title VARCHAR(200),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_conversation_agent FOREIGN KEY (agent_id) REFERENCES agent_config (id)
);

CREATE TABLE chat_message (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    role VARCHAR(30) NOT NULL,
    content LONGTEXT NOT NULL,
    metadata_json LONGTEXT,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_message_conversation FOREIGN KEY (conversation_id) REFERENCES conversation (id)
);

CREATE INDEX idx_message_conversation_created
    ON chat_message (conversation_id, created_at);

CREATE TABLE knowledge_base (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(500),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

CREATE TABLE knowledge_document (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    knowledge_base_id BIGINT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120),
    storage_path VARCHAR(500) NOT NULL,
    checksum VARCHAR(128) NOT NULL,
    status VARCHAR(30) NOT NULL,
    error_message VARCHAR(1000),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_document_knowledge_base
        FOREIGN KEY (knowledge_base_id) REFERENCES knowledge_base (id)
);

CREATE TABLE agent_skill (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    agent_id BIGINT NOT NULL,
    skill_key VARCHAR(100) NOT NULL,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(500) NOT NULL,
    instructions LONGTEXT NOT NULL,
    allowed_tools_json LONGTEXT,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_agent_skill_key UNIQUE (agent_id, skill_key),
    CONSTRAINT fk_skill_agent FOREIGN KEY (agent_id) REFERENCES agent_config (id)
);

CREATE TABLE mcp_server (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    agent_id BIGINT NOT NULL,
    name VARCHAR(160) NOT NULL,
    transport VARCHAR(30) NOT NULL,
    endpoint VARCHAR(500),
    command_name VARCHAR(255),
    arguments_json LONGTEXT,
    environment_refs_json LONGTEXT,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_mcp_server_agent FOREIGN KEY (agent_id) REFERENCES agent_config (id)
);

CREATE TABLE tool_execution (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    message_id BIGINT,
    tool_name VARCHAR(160) NOT NULL,
    source_type VARCHAR(30) NOT NULL,
    request_json LONGTEXT,
    response_json LONGTEXT,
    status VARCHAR(30) NOT NULL,
    duration_ms BIGINT,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_tool_conversation FOREIGN KEY (conversation_id) REFERENCES conversation (id),
    CONSTRAINT fk_tool_message FOREIGN KEY (message_id) REFERENCES chat_message (id)
);

INSERT INTO agent_config (slug, name, description, system_prompt, model_name)
VALUES (
    'java-learning-assistant',
    'Java 后端学习助手',
    '帮助理解 Java、Spring Boot 和后端工程实践',
    '你是一名严谨的 Java 后端学习助手。优先解释原理，再给出可运行的最小示例；不确定时明确说明。',
    'qwen-plus'
);
