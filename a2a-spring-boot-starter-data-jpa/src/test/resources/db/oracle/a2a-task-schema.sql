CREATE TABLE a2a_spring_task (
    task_id VARCHAR2(255 CHAR) NOT NULL PRIMARY KEY,
    context_id VARCHAR2(255 CHAR),
    task_state VARCHAR2(64 CHAR),
    status_epoch_second NUMBER(19),
    status_nanosecond NUMBER(10),
    page_timestamp_epoch_milli NUMBER(19) NOT NULL,
    finalized_at_epoch_milli NUMBER(19),
    task_json CLOB NOT NULL,
    row_version NUMBER(19) NOT NULL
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
CREATE TABLE application_record (
    id NUMBER(19) PRIMARY KEY,
    marker VARCHAR2(80 CHAR) NOT NULL
);
INSERT INTO application_record (id, marker) VALUES (1, 'leave-this-row-alone');
CREATE TABLE application_owned_entity (
    id NUMBER(19) PRIMARY KEY,
    payload VARCHAR2(120 CHAR) NOT NULL
);
INSERT INTO application_owned_entity (id, payload) VALUES (1, 'application-jpa-entity-is-still-managed');
