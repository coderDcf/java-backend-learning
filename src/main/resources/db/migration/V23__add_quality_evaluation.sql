ALTER TABLE conversation
    ADD COLUMN source_type VARCHAR(30) NOT NULL DEFAULT 'CHAT';

CREATE TABLE quality_eval_dataset (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(1000),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

CREATE TABLE quality_eval_dataset_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    dataset_id BIGINT NOT NULL,
    version_no INT NOT NULL,
    passing_score INT NOT NULL DEFAULT 80,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_quality_eval_dataset_version UNIQUE (dataset_id, version_no),
    CONSTRAINT fk_quality_eval_version_dataset
        FOREIGN KEY (dataset_id) REFERENCES quality_eval_dataset (id) ON DELETE CASCADE
);

CREATE TABLE quality_eval_case (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    dataset_version_id BIGINT NOT NULL,
    name VARCHAR(200) NOT NULL,
    user_input LONGTEXT NOT NULL,
    expected_answer LONGTEXT,
    reference_facts_json LONGTEXT NOT NULL,
    priority VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    sort_order INT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_quality_eval_case_order UNIQUE (dataset_version_id, sort_order),
    CONSTRAINT fk_quality_eval_case_version
        FOREIGN KEY (dataset_version_id) REFERENCES quality_eval_dataset_version (id) ON DELETE CASCADE
);

CREATE TABLE quality_eval_metric (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    dataset_version_id BIGINT NOT NULL,
    name VARCHAR(160) NOT NULL,
    metric_type VARCHAR(40) NOT NULL,
    configuration_json LONGTEXT NOT NULL,
    weight INT NOT NULL DEFAULT 1,
    required_flag BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_quality_eval_metric_order UNIQUE (dataset_version_id, sort_order),
    CONSTRAINT fk_quality_eval_metric_version
        FOREIGN KEY (dataset_version_id) REFERENCES quality_eval_dataset_version (id) ON DELETE CASCADE
);

CREATE TABLE quality_eval_experiment (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    dataset_version_id BIGINT NOT NULL,
    agent_id BIGINT NOT NULL,
    name VARCHAR(200) NOT NULL,
    status VARCHAR(30) NOT NULL,
    total_cases INT NOT NULL,
    completed_cases INT NOT NULL DEFAULT 0,
    passed_cases INT NOT NULL DEFAULT 0,
    average_score DECIMAL(6, 2),
    agent_snapshot_json LONGTEXT NOT NULL,
    error_message VARCHAR(1000),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    started_at TIMESTAMP(6),
    completed_at TIMESTAMP(6),
    CONSTRAINT fk_quality_eval_experiment_version
        FOREIGN KEY (dataset_version_id) REFERENCES quality_eval_dataset_version (id),
    CONSTRAINT fk_quality_eval_experiment_agent
        FOREIGN KEY (agent_id) REFERENCES agent_config (id)
);

CREATE INDEX idx_quality_eval_experiment_agent_created
    ON quality_eval_experiment (agent_id, created_at);

CREATE INDEX idx_quality_eval_experiment_status
    ON quality_eval_experiment (status, created_at);

CREATE TABLE quality_eval_case_run (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    experiment_id BIGINT NOT NULL,
    case_id BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL,
    session_id VARCHAR(64),
    task_id VARCHAR(64),
    trace_run_id BIGINT,
    response_text LONGTEXT,
    error_message VARCHAR(1000),
    duration_ms BIGINT,
    total_tokens INT,
    citation_count INT NOT NULL DEFAULT 0,
    tool_names_json LONGTEXT NOT NULL,
    score DECIMAL(6, 2),
    passed BOOLEAN,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    started_at TIMESTAMP(6),
    completed_at TIMESTAMP(6),
    CONSTRAINT uk_quality_eval_case_run UNIQUE (experiment_id, case_id),
    CONSTRAINT fk_quality_eval_case_run_experiment
        FOREIGN KEY (experiment_id) REFERENCES quality_eval_experiment (id) ON DELETE CASCADE,
    CONSTRAINT fk_quality_eval_case_run_case
        FOREIGN KEY (case_id) REFERENCES quality_eval_case (id),
    CONSTRAINT fk_quality_eval_case_run_trace
        FOREIGN KEY (trace_run_id) REFERENCES evaluation_run (id)
);

CREATE INDEX idx_quality_eval_case_run_experiment
    ON quality_eval_case_run (experiment_id, id);

CREATE TABLE quality_eval_score (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    case_run_id BIGINT NOT NULL,
    metric_id BIGINT NOT NULL,
    metric_name VARCHAR(160) NOT NULL,
    metric_type VARCHAR(40) NOT NULL,
    score DECIMAL(6, 2) NOT NULL,
    passed BOOLEAN NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_quality_eval_score UNIQUE (case_run_id, metric_id),
    CONSTRAINT fk_quality_eval_score_case_run
        FOREIGN KEY (case_run_id) REFERENCES quality_eval_case_run (id) ON DELETE CASCADE,
    CONSTRAINT fk_quality_eval_score_metric
        FOREIGN KEY (metric_id) REFERENCES quality_eval_metric (id)
);
