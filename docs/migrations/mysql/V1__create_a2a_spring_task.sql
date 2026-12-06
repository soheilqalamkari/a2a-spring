CREATE TABLE a2a_spring_task (
    task_id VARCHAR(255) NOT NULL PRIMARY KEY,
    context_id VARCHAR(255),
    task_state VARCHAR(64),
    status_epoch_second BIGINT,
    status_nanosecond INTEGER,
    page_timestamp_epoch_milli BIGINT NOT NULL,
    finalized_at_epoch_milli BIGINT,
    task_json LONGTEXT NOT NULL,
    row_version BIGINT NOT NULL
);
CREATE INDEX idx_a2a_spring_task_page
    ON a2a_spring_task (page_timestamp_epoch_milli DESC, task_id ASC);
CREATE INDEX idx_a2a_spring_task_context_page
    ON a2a_spring_task (context_id, page_timestamp_epoch_milli DESC, task_id ASC);
CREATE INDEX idx_a2a_spring_task_state_page
    ON a2a_spring_task (task_state, page_timestamp_epoch_milli DESC, task_id ASC);
CREATE INDEX idx_a2a_spring_task_finalized
    ON a2a_spring_task (task_state, finalized_at_epoch_milli);
CREATE INDEX idx_a2a_spring_task_status_filter
    ON a2a_spring_task (status_epoch_second, status_nanosecond);
