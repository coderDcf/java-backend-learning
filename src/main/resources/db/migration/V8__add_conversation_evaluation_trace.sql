CREATE TABLE evaluation_run (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    session_id VARCHAR(64) NOT NULL,
    task_id VARCHAR(64) NOT NULL,
    status VARCHAR(30) NOT NULL,
    provider VARCHAR(60) NOT NULL,
    model_name VARCHAR(120) NOT NULL,
    user_message LONGTEXT NOT NULL,
    response_text LONGTEXT,
    error_message LONGTEXT,
    prompt_tokens INT,
    completion_tokens INT,
    total_tokens INT,
    duration_ms BIGINT NOT NULL,
    event_count INT NOT NULL,
    started_at TIMESTAMP(6) NOT NULL,
    completed_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_evaluation_run_task UNIQUE (task_id)
);

CREATE INDEX idx_evaluation_run_started
    ON evaluation_run (started_at);

CREATE INDEX idx_evaluation_run_session
    ON evaluation_run (session_id, started_at);

CREATE TABLE evaluation_event (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    run_id BIGINT NOT NULL,
    sequence_no INT NOT NULL,
    event_type VARCHAR(60) NOT NULL,
    stage VARCHAR(40) NOT NULL,
    title VARCHAR(200) NOT NULL,
    payload_json LONGTEXT NOT NULL,
    duration_ms BIGINT,
    offset_ms BIGINT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_evaluation_event_sequence UNIQUE (run_id, sequence_no),
    CONSTRAINT fk_evaluation_event_run
        FOREIGN KEY (run_id) REFERENCES evaluation_run (id)
);

CREATE INDEX idx_evaluation_event_run
    ON evaluation_event (run_id, sequence_no);
