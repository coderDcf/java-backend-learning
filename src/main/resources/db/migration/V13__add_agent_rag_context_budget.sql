ALTER TABLE agent_config
    ADD COLUMN rag_context_token_budget INT NOT NULL DEFAULT 1200;
