CREATE TABLE agent_knowledge_base (
    agent_id BIGINT NOT NULL,
    knowledge_base_id BIGINT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (agent_id, knowledge_base_id),
    CONSTRAINT fk_agent_knowledge_agent
        FOREIGN KEY (agent_id) REFERENCES agent_config (id) ON DELETE CASCADE,
    CONSTRAINT fk_agent_knowledge_base
        FOREIGN KEY (knowledge_base_id) REFERENCES knowledge_base (id)
);

CREATE INDEX idx_agent_knowledge_base
    ON agent_knowledge_base (knowledge_base_id, agent_id);

CREATE TABLE agent_tool (
    agent_id BIGINT NOT NULL,
    tool_name VARCHAR(160) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (agent_id, tool_name),
    CONSTRAINT fk_agent_tool_agent
        FOREIGN KEY (agent_id) REFERENCES agent_config (id) ON DELETE CASCADE
);

INSERT INTO agent_knowledge_base (agent_id, knowledge_base_id)
SELECT agent.id, knowledge_base.id
FROM agent_config agent
JOIN knowledge_base ON knowledge_base.active = TRUE
WHERE agent.slug = 'java-learning-assistant';

INSERT INTO agent_tool (agent_id, tool_name)
SELECT id, 'get_league_of_legends_overview'
FROM agent_config WHERE slug = 'java-learning-assistant';

INSERT INTO agent_tool (agent_id, tool_name)
SELECT id, 'get_lol_position_guide'
FROM agent_config WHERE slug = 'java-learning-assistant';

INSERT INTO agent_tool (agent_id, tool_name)
SELECT id, 'get_lol_match_phase_guide'
FROM agent_config WHERE slug = 'java-learning-assistant';

INSERT INTO agent_tool (agent_id, tool_name)
SELECT id, 'explain_lol_term'
FROM agent_config WHERE slug = 'java-learning-assistant';
