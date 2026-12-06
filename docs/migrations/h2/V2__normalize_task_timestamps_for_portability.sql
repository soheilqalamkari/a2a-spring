ALTER TABLE a2a_spring_task ADD COLUMN page_timestamp_epoch_milli BIGINT;
ALTER TABLE a2a_spring_task ADD COLUMN finalized_at_epoch_milli BIGINT;

UPDATE a2a_spring_task
SET page_timestamp_epoch_milli = CASE
        WHEN page_timestamp = TIMESTAMP WITH TIME ZONE '0001-01-01 00:00:00+00:00'
            THEN -9223372036854775808
        ELSE DATEDIFF('MILLISECOND',
            TIMESTAMP WITH TIME ZONE '1970-01-01 00:00:00+00:00', page_timestamp)
    END,
    finalized_at_epoch_milli = CASE
        WHEN finalized_at IS NULL THEN NULL
        ELSE DATEDIFF('MILLISECOND',
            TIMESTAMP WITH TIME ZONE '1970-01-01 00:00:00+00:00', finalized_at)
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
