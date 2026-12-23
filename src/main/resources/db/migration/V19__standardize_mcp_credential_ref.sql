UPDATE mcp_server_config
SET credential_ref = CASE
        WHEN auth_type = 'BEARER' THEN 'EMBEDDING_API_KEY'
        ELSE NULL
    END,
    updated_at = CURRENT_TIMESTAMP(6);
