ALTER TABLE a2a_spring_task ADD COLUMN page_timestamp_epoch_milli BIGINT;
ALTER TABLE a2a_spring_task ADD COLUMN finalized_at_epoch_milli BIGINT;

UPDATE a2a_spring_task
SET page_timestamp_epoch_milli = CASE
        WHEN page_timestamp = TIMESTAMPTZ '0001-01-01 00:00:00+00'
            THEN -9223372036854775808
        ELSE floor(extract(epoch FROM page_timestamp) * 1000)::BIGINT
    END,
    finalized_at_epoch_milli = CASE
        WHEN finalized_at IS NULL THEN NULL
        ELSE floor(extract(epoch FROM finalized_at) * 1000)::BIGINT
    END;

ALTER TABLE a2a_spring_task ALTER COLUMN page_timestamp_epoch_milli SET NOT NULL;
ALTER TABLE a2a_spring_task ALTER COLUMN page_timestamp DROP NOT NULL;
DROP INDEX idx_a2a_spring_task_page;
DROP INDEX idx_a2a_spring_task_context_page;
DROP INDEX idx_a2a_spring_task_state_page;
DROP INDEX idx_a2a_spring_task_finalized;
CREATE INDEX idx_a2a_spring_task_page
    ON a2a_spring_task (page_timestamp_epoch_milli DESC, task_id ASC);
CREATE INDEX idx_a2a_spring_task_context_page
    ON a2a_spring_task (context_id, page_timestamp_epoch_milli DESC, task_id ASC);
CREATE INDEX idx_a2a_spring_task_state_page
    ON a2a_spring_task (task_state, page_timestamp_epoch_milli DESC, task_id ASC);
CREATE INDEX idx_a2a_spring_task_finalized
    ON a2a_spring_task (task_state, finalized_at_epoch_milli);
