ALTER TABLE chat_message
    ADD COLUMN prompt_tokens INT;

ALTER TABLE chat_message
    ADD COLUMN completion_tokens INT;

ALTER TABLE chat_message
    ADD COLUMN total_tokens INT;
