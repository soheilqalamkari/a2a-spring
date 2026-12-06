package io.a2aspring.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "a2a_spring_task", indexes = {
        @Index(name = "idx_a2a_spring_task_page", columnList = "page_timestamp_epoch_milli DESC, task_id ASC"),
        @Index(name = "idx_a2a_spring_task_context_page", columnList = "context_id, page_timestamp_epoch_milli DESC, task_id ASC"),
        @Index(name = "idx_a2a_spring_task_state_page", columnList = "task_state, page_timestamp_epoch_milli DESC, task_id ASC"),
        @Index(name = "idx_a2a_spring_task_finalized", columnList = "task_state, finalized_at_epoch_milli"),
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

    @Column(name = "page_timestamp_epoch_milli", nullable = false)
    private Long pageTimestampEpochMilli;

    @Column(name = "finalized_at_epoch_milli")
    private Long finalizedAtEpochMilli;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(name = "task_json", nullable = false)
    private String taskJson;

    @Version
    @Column(name = "row_version", nullable = false)
    private long version;

    protected A2ATaskEntity() { }

    public A2ATaskEntity(String taskId, String contextId, String taskState, Long statusEpochSecond,
                         Integer statusNanosecond,
                         Long pageTimestampEpochMilli,
                         Long finalizedAtEpochMilli, String taskJson) {
        this.taskId = taskId;
        this.contextId = contextId;
        this.taskState = taskState;
        this.statusEpochSecond = statusEpochSecond;
        this.statusNanosecond = statusNanosecond;
        this.pageTimestampEpochMilli = pageTimestampEpochMilli;
        this.finalizedAtEpochMilli = finalizedAtEpochMilli;
        this.taskJson = taskJson;
    }

    public String getTaskId() { return taskId; }
    public String getContextId() { return contextId; }
    public String getTaskState() { return taskState; }
    public Long getStatusEpochSecond() { return statusEpochSecond; }
    public Integer getStatusNanosecond() { return statusNanosecond; }
    public Long getPageTimestampEpochMilli() { return pageTimestampEpochMilli; }
    public Long getFinalizedAtEpochMilli() { return finalizedAtEpochMilli; }
    public String getTaskJson() { return taskJson; }
    public long getVersion() { return version; }

    public void replace(String contextId, String taskState, Long statusEpochSecond,
                        Integer statusNanosecond, Long pageTimestampEpochMilli,
                        Long finalizedAtEpochMilli, String taskJson) {
        this.contextId = contextId;
        this.taskState = taskState;
        this.statusEpochSecond = statusEpochSecond;
        this.statusNanosecond = statusNanosecond;
        this.pageTimestampEpochMilli = pageTimestampEpochMilli;
        this.finalizedAtEpochMilli = finalizedAtEpochMilli;
        this.taskJson = taskJson;
    }
}
