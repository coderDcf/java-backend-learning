CREATE TABLE skill_config (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    skill_key VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(500) NOT NULL,
    instructions LONGTEXT NOT NULL,
    priority INT NOT NULL DEFAULT 100,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

CREATE TABLE agent_skill_binding (
    agent_id BIGINT NOT NULL,
    skill_id BIGINT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (agent_id, skill_id),
    CONSTRAINT fk_agent_skill_binding_agent
        FOREIGN KEY (agent_id) REFERENCES agent_config (id) ON DELETE CASCADE,
    CONSTRAINT fk_agent_skill_binding_skill
        FOREIGN KEY (skill_id) REFERENCES skill_config (id)
);

CREATE INDEX idx_agent_skill_binding_skill
    ON agent_skill_binding (skill_id, agent_id);

INSERT INTO skill_config (skill_key, name, description, instructions, active)
SELECT legacy.skill_key, legacy.name, legacy.description, legacy.instructions, legacy.enabled
FROM agent_skill legacy
WHERE legacy.id = (
    SELECT MIN(candidate.id)
    FROM agent_skill candidate
    WHERE candidate.skill_key = legacy.skill_key
);

INSERT INTO agent_skill_binding (agent_id, skill_id)
SELECT legacy.agent_id, skill.id
FROM agent_skill legacy
JOIN skill_config skill ON skill.skill_key = legacy.skill_key;
