ALTER TABLE chat_message
    ADD COLUMN reasoning_summary VARCHAR(1000);

ALTER TABLE chat_message
    ADD COLUMN reasoning_model VARCHAR(120);

ALTER TABLE chat_message
    ADD COLUMN reasoning_duration_ms BIGINT;

ALTER TABLE chat_message
    ADD COLUMN reasoning_citation_count INT;

ALTER TABLE chat_message
    ADD COLUMN reasoning_tool_count INT;
