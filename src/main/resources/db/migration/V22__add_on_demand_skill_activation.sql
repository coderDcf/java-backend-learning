CREATE TABLE skill_intent_example (
    skill_id BIGINT NOT NULL,
    example_text VARCHAR(500) NOT NULL,
    sort_order INT NOT NULL,
    PRIMARY KEY (skill_id, sort_order),
    CONSTRAINT uk_skill_intent_example UNIQUE (skill_id, example_text),
    CONSTRAINT fk_skill_intent_example_skill
        FOREIGN KEY (skill_id) REFERENCES skill_config (id) ON DELETE CASCADE
);

CREATE TABLE skill_tool_dependency (
    skill_id BIGINT NOT NULL,
    tool_name VARCHAR(160) NOT NULL,
    PRIMARY KEY (skill_id, tool_name),
    CONSTRAINT fk_skill_tool_dependency_skill
        FOREIGN KEY (skill_id) REFERENCES skill_config (id) ON DELETE CASCADE
);

CREATE TABLE skill_mcp_dependency (
    skill_id BIGINT NOT NULL,
    server_key VARCHAR(100) NOT NULL,
    PRIMARY KEY (skill_id, server_key),
    CONSTRAINT fk_skill_mcp_dependency_skill
        FOREIGN KEY (skill_id) REFERENCES skill_config (id) ON DELETE CASCADE
);

ALTER TABLE skill_invocation
    ADD COLUMN activation_source VARCHAR(30) NOT NULL DEFAULT 'LEGACY_BOUND';

ALTER TABLE skill_invocation
    ADD COLUMN activation_reason VARCHAR(500);
