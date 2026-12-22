ALTER TABLE evaluation_run
    ADD COLUMN agent_id BIGINT;

UPDATE evaluation_run
SET agent_id = (
    SELECT c.agent_id
    FROM conversation c
    WHERE c.session_id = evaluation_run.session_id
)
WHERE EXISTS (
    SELECT 1
    FROM conversation c
    WHERE c.session_id = evaluation_run.session_id
);

CREATE INDEX idx_evaluation_run_agent_started
    ON evaluation_run (agent_id, started_at);

ALTER TABLE evaluation_run
    ADD CONSTRAINT fk_evaluation_run_agent
        FOREIGN KEY (agent_id) REFERENCES agent_config (id);
