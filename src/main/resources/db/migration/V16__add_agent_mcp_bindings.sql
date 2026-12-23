CREATE TABLE agent_mcp_server_binding (
    agent_id BIGINT NOT NULL,
    server_key VARCHAR(100) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (agent_id, server_key),
    CONSTRAINT fk_agent_mcp_binding_agent
        FOREIGN KEY (agent_id) REFERENCES agent_config (id) ON DELETE CASCADE
);

CREATE INDEX idx_agent_mcp_binding_server
    ON agent_mcp_server_binding (server_key);

INSERT INTO agent_mcp_server_binding (agent_id, server_key)
SELECT id, 'web-search'
FROM agent_config
WHERE slug = 'java-learning-assistant';
