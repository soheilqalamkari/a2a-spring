CREATE TABLE a2a_spring_task (
    task_id VARCHAR(255) NOT NULL PRIMARY KEY,
    context_id VARCHAR(255),
    task_state VARCHAR(64),
    status_epoch_second BIGINT,
    status_nanosecond INTEGER,
    page_timestamp TIMESTAMP WITH TIME ZONE NOT NULL,
    finalized_at TIMESTAMP WITH TIME ZONE,
    task_json TEXT NOT NULL,
    row_version BIGINT NOT NULL
);
CREATE INDEX idx_a2a_spring_task_page
    ON a2a_spring_task (page_timestamp DESC, task_id ASC);
CREATE INDEX idx_a2a_spring_task_context_page
    ON a2a_spring_task (context_id, page_timestamp DESC, task_id ASC);
CREATE INDEX idx_a2a_spring_task_state_page
    ON a2a_spring_task (task_state, page_timestamp DESC, task_id ASC);
CREATE INDEX idx_a2a_spring_task_finalized
    ON a2a_spring_task (task_state, finalized_at);
CREATE INDEX idx_a2a_spring_task_status_filter
    ON a2a_spring_task (status_epoch_second, status_nanosecond);
