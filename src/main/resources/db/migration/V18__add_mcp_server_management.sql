CREATE TABLE mcp_server_config (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    server_key VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    endpoint VARCHAR(1000) NOT NULL,
    transport VARCHAR(30) NOT NULL,
    auth_type VARCHAR(30) NOT NULL,
    credential_ref VARCHAR(120),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

INSERT INTO mcp_server_config (
    server_key, name, endpoint, transport, auth_type, credential_ref, enabled
) VALUES (
    'web-search',
    '百炼联网搜索',
    'https://cn-beijing.maas.qianwenaiapi.com/api/v1/mcps/WebSearch/mcp',
    'STREAMABLE_HTTP',
    'BEARER',
    'EMBEDDING_API_KEY',
    TRUE
);
