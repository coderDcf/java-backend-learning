CREATE TABLE skill_invocation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    skill_id BIGINT NOT NULL,
    agent_id BIGINT NOT NULL,
    session_id VARCHAR(64) NOT NULL,
    task_id VARCHAR(64) NOT NULL,
    skill_key VARCHAR(100) NOT NULL,
    skill_name VARCHAR(160) NOT NULL,
    model_name VARCHAR(120) NOT NULL,
    status VARCHAR(30) NOT NULL,
    duration_ms BIGINT,
    error_message VARCHAR(1000),
    started_at TIMESTAMP(6) NOT NULL,
    completed_at TIMESTAMP(6),
    CONSTRAINT uk_skill_invocation_task UNIQUE (skill_id, task_id),
    CONSTRAINT fk_skill_invocation_skill
        FOREIGN KEY (skill_id) REFERENCES skill_config (id),
    CONSTRAINT fk_skill_invocation_agent
        FOREIGN KEY (agent_id) REFERENCES agent_config (id)
);

CREATE INDEX idx_skill_invocation_skill_started
    ON skill_invocation (skill_id, started_at);

CREATE INDEX idx_skill_invocation_agent_started
    ON skill_invocation (agent_id, started_at);
