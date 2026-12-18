ALTER TABLE conversation
    ADD COLUMN session_id VARCHAR(64) NOT NULL;

ALTER TABLE conversation
    ADD CONSTRAINT uk_conversation_session UNIQUE (session_id);

ALTER TABLE chat_message
    ADD COLUMN task_id VARCHAR(64) NOT NULL;

CREATE INDEX idx_message_task
    ON chat_message (task_id);

CREATE UNIQUE INDEX uk_message_task_role
    ON chat_message (task_id, role);
