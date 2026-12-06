package io.a2aspring.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "a2a_spring_task", indexes = {
        @Index(name = "idx_a2a_spring_task_page", columnList = "page_timestamp DESC, task_id ASC"),
        @Index(name = "idx_a2a_spring_task_context_page", columnList = "context_id, page_timestamp DESC, task_id ASC"),
        @Index(name = "idx_a2a_spring_task_state_page", columnList = "task_state, page_timestamp DESC, task_id ASC"),
        @Index(name = "idx_a2a_spring_task_finalized", columnList = "task_state, finalized_at"),
        @Index(name = "idx_a2a_spring_task_status_filter", columnList = "status_epoch_second, status_nanosecond")
})
public class A2ATaskEntity {
    @Id
    @Column(name = "task_id", nullable = false, length = 255)
    private String taskId;

    @Column(name = "context_id", length = 255)
    private String contextId;

    @Column(name = "task_state", length = 64)
    private String taskState;

    @Column(name = "status_epoch_second")
    private Long statusEpochSecond;

    @Column(name = "status_nanosecond")
    private Integer statusNanosecond;

    @Column(name = "page_timestamp", nullable = false)
    private Instant pageTimestamp;

    @Column(name = "finalized_at")
    private Instant finalizedAt;

    @Column(name = "task_json", nullable = false, columnDefinition = "text")
    private String taskJson;

    @Version
    @Column(name = "row_version", nullable = false)
    private long version;

    protected A2ATaskEntity() { }

    public A2ATaskEntity(String taskId, String contextId, String taskState, Long statusEpochSecond,
                         Integer statusNanosecond,
                         Instant pageTimestamp,
                         Instant finalizedAt, String taskJson) {
        this.taskId = taskId;
        this.contextId = contextId;
        this.taskState = taskState;
        this.statusEpochSecond = statusEpochSecond;
        this.statusNanosecond = statusNanosecond;
        this.pageTimestamp = pageTimestamp;
        this.finalizedAt = finalizedAt;
        this.taskJson = taskJson;
    }

    public String getTaskId() { return taskId; }
    public String getContextId() { return contextId; }
    public String getTaskState() { return taskState; }
    public Long getStatusEpochSecond() { return statusEpochSecond; }
    public Integer getStatusNanosecond() { return statusNanosecond; }
    public Instant getPageTimestamp() { return pageTimestamp; }
    public Instant getFinalizedAt() { return finalizedAt; }
    public String getTaskJson() { return taskJson; }
    public long getVersion() { return version; }

    public void replace(String contextId, String taskState, Long statusEpochSecond,
                        Integer statusNanosecond, Instant pageTimestamp,
                        Instant finalizedAt, String taskJson) {
        this.contextId = contextId;
        this.taskState = taskState;
        this.statusEpochSecond = statusEpochSecond;
        this.statusNanosecond = statusNanosecond;
        this.pageTimestamp = pageTimestamp;
        this.finalizedAt = finalizedAt;
        this.taskJson = taskJson;
    }
}
