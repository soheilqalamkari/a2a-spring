package io.a2aspring.jpa;

import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import org.a2aproject.sdk.jsonrpc.common.wrappers.ListTasksResult;
import org.a2aproject.sdk.jsonrpc.common.json.JsonUtil;
import org.a2aproject.sdk.jsonrpc.common.json.JsonProcessingException;
import org.a2aproject.sdk.server.ServerCallContext;
import org.a2aproject.sdk.server.tasks.TaskStateProvider;
import org.a2aproject.sdk.server.tasks.TaskStore;
import org.a2aproject.sdk.server.tasks.TaskStoreException;
import org.a2aproject.sdk.spec.ListTasksParams;
import org.a2aproject.sdk.spec.Task;
import org.a2aproject.sdk.spec.TaskState;
import org.a2aproject.sdk.spec.TaskStatus;
import org.a2aproject.sdk.spec.util.PageToken;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Spring-managed JPA implementation of the official SDK task-store contracts. */
public class SpringJpaTaskStore implements TaskStore, TaskStateProvider {
    private static final int LOCK_COUNT = 256;
    public static final long DEFAULT_REPLICATION_GRACE_PERIOD_SECONDS = 15;
    private static final long NULL_STATUS_SORT_TIMESTAMP = Long.MIN_VALUE;
    private static final Instant NULL_STATUS_SORT_TOKEN_TIMESTAMP = Instant.parse("0001-01-01T00:00:00Z");

    private final EntityManager entityManager;
    private final TransactionTemplate transactions;
    private final long replicationGracePeriodSeconds;
    private final ReentrantLock[] taskLocks = new ReentrantLock[LOCK_COUNT];

    public SpringJpaTaskStore(EntityManager entityManager, PlatformTransactionManager transactionManager) {
        this(entityManager, transactionManager, DEFAULT_REPLICATION_GRACE_PERIOD_SECONDS);
    }

    public SpringJpaTaskStore(EntityManager entityManager, PlatformTransactionManager transactionManager,
                              long replicationGracePeriodSeconds) {
        if (replicationGracePeriodSeconds < 0) {
            throw new IllegalArgumentException("Replication grace period must not be negative");
        }
        this.entityManager = entityManager;
        this.replicationGracePeriodSeconds = replicationGracePeriodSeconds;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        for (int i = 0; i < taskLocks.length; i++) {
            taskLocks[i] = new ReentrantLock();
        }
    }

    @Override
    public void save(Task task, boolean isReplicated) {
        if (task == null || task.id() == null || task.id().isBlank()) {
            throw new TaskStoreException("Cannot persist a task without an id");
        }
        ReentrantLock lock = lockFor(task.id());
        lock.lock();
        try {
            transactions.executeWithoutResult(status -> {
                try {
                    A2ATaskEntity entity = entityManager.find(A2ATaskEntity.class, task.id());
                    if (entity == null) {
                        entity = new A2ATaskEntity(task.id(), task.contextId(), stateName(task),
                                statusEpochSecond(task), statusNanosecond(task), pageTimestampEpochMilli(task),
                                finalizedAtEpochMilli(task, null), serialize(task));
                        entityManager.persist(entity);
                    } else {
                        entity.replace(task.contextId(), stateName(task), statusEpochSecond(task),
                                statusNanosecond(task), pageTimestampEpochMilli(task),
                                finalizedAtEpochMilli(task, entity.getFinalizedAtEpochMilli()),
                                serialize(task));
                    }
                    entityManager.flush();
                } catch (RuntimeException ex) {
                    throw storageFailure("save", task.id(), ex);
                }
            });
        } catch (TaskStoreException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw storageFailure("save", task.id(), ex);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Task get(String taskId) {
        if (taskId == null) return null;
        try {
            return transactions.execute(status -> {
                List<?> rows = entityManager.createQuery(
                                "select t.taskJson from A2ATaskEntity t where t.taskId = :id", String.class)
                        .setParameter("id", taskId).getResultList();
                return rows.isEmpty() ? null : deserialize((String) rows.get(0), taskId);
            });
        } catch (RuntimeException ex) {
            throw storageFailure("read", taskId, ex);
        }
    }

    @Override
    public void delete(String taskId) {
        if (taskId == null) return;
        ReentrantLock lock = lockFor(taskId);
        lock.lock();
        try {
            transactions.executeWithoutResult(status -> {
                entityManager.createQuery("delete from A2ATaskEntity t where t.taskId = :id")
                        .setParameter("id", taskId).executeUpdate();
            });
        } catch (RuntimeException ex) {
            throw storageFailure("delete", taskId, ex);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public ListTasksResult list(ListTasksParams params, ServerCallContext context) {
        ListTasksParams effective = params == null ? new ListTasksParams() : params;
        int pageSize = effective.getEffectivePageSize();
        Cursor cursor = decodeCursor(effective.pageToken());
        try {
            return transactions.execute(status -> listInTransaction(effective, pageSize, cursor));
        } catch (RuntimeException ex) {
            throw storageFailure("list", null, ex);
        }
    }

    private ListTasksResult listInTransaction(ListTasksParams p, int pageSize, Cursor cursor) {
        String filterClause = whereClause(p, null);
        var countQuery = entityManager.createQuery("select count(t) from A2ATaskEntity t" + filterClause, Long.class);
        bindFilters(countQuery, p, null);
        int total = Math.toIntExact(countQuery.getSingleResult());

        String select = "select t.taskId, t.taskJson, t.pageTimestampEpochMilli from A2ATaskEntity t" + whereClause(p, cursor)
                + " order by t.pageTimestampEpochMilli desc, t.taskId asc";
        var pageQuery = entityManager.createQuery(select, Object[].class);
        bindFilters(pageQuery, p, cursor);
        pageQuery.setMaxResults(pageSize + 1);
        List<Object[]> rows = pageQuery.getResultList();
        boolean hasMore = rows.size() > pageSize;
        if (hasMore) rows = rows.subList(0, pageSize);

        List<Task> tasks = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            String taskId = (String) row[0];
            Task task = deserialize((String) row[1], taskId);
            tasks.add(transform(task, p.getEffectiveHistoryLength(), p.shouldIncludeArtifacts()));
        }
        String next = hasMore && !rows.isEmpty() ? encodeCursor(rows.get(rows.size() - 1)) : null;
        return new ListTasksResult(tasks, total, tasks.size(), next);
    }

    private static String whereClause(ListTasksParams p, Cursor cursor) {
        List<String> conditions = new ArrayList<>();
        if (p.contextId() != null) conditions.add("t.contextId = :contextId");
        if (p.status() != null) conditions.add("t.taskState = :taskState");
        if (p.statusTimestampAfter() != null) {
            conditions.add("(t.statusEpochSecond > :afterEpochSecond or "
                    + "(t.statusEpochSecond = :afterEpochSecond and t.statusNanosecond > :afterNanosecond))");
        }
        if (cursor != null) {
            conditions.add("(t.pageTimestampEpochMilli < :cursorTimestamp or "
                    + "(t.pageTimestampEpochMilli = :cursorTimestamp and t.taskId > :cursorId))");
        }
        return conditions.isEmpty() ? "" : " where " + String.join(" and ", conditions);
    }

    private static void bindFilters(jakarta.persistence.Query query, ListTasksParams p, Cursor cursor) {
        if (p.contextId() != null) query.setParameter("contextId", p.contextId());
        if (p.status() != null) query.setParameter("taskState", p.status().name());
        if (p.statusTimestampAfter() != null) {
            Instant after = p.statusTimestampAfter();
            query.setParameter("afterEpochSecond", after.getEpochSecond());
            query.setParameter("afterNanosecond", after.getNano());
        }
        if (cursor != null) {
            query.setParameter("cursorTimestamp", cursor.timestampEpochMilli());
            query.setParameter("cursorId", cursor.taskId());
        }
    }

    @Override
    public boolean isTaskActive(String taskId) {
        if (taskId == null) return false;
        try {
            return Boolean.TRUE.equals(transactions.execute(status -> {
                List<Object[]> rows = entityManager.createQuery(
                                "select t.taskState, t.finalizedAtEpochMilli from A2ATaskEntity t where t.taskId = :id",
                                Object[].class)
                        .setParameter("id", taskId).getResultList();
                if (rows.isEmpty()) return false;
                String state = (String) rows.get(0)[0];
                if (state == null || !TaskState.valueOf(state).isFinal()) return true;
                Long finalizedAtEpochMilli = (Long) rows.get(0)[1];
                return finalizedAtEpochMilli != null
                        && Instant.now().isBefore(Instant.ofEpochMilli(finalizedAtEpochMilli)
                        .plus(Duration.ofSeconds(replicationGracePeriodSeconds)));
            }));
        } catch (RuntimeException ex) {
            throw storageFailure("check active state for", taskId, ex);
        }
    }

    @Override
    public boolean isTaskFinalized(String taskId) {
        if (taskId == null) return false;
        try {
            return Boolean.TRUE.equals(transactions.execute(status -> {
                List<String> states = entityManager.createQuery(
                                "select t.taskState from A2ATaskEntity t where t.taskId = :id", String.class)
                        .setParameter("id", taskId).getResultList();
                return !states.isEmpty() && states.get(0) != null && TaskState.valueOf(states.get(0)).isFinal();
            }));
        } catch (RuntimeException ex) {
            throw storageFailure("check finalized state for", taskId, ex);
        }
    }

    private String serialize(Task task) {
        try {
            return JsonUtil.toJson(task);
        } catch (JsonProcessingException ex) {
            throw new TaskStoreException("Could not serialize task " + task.id(), task.id(), ex);
        }
    }

    private Task deserialize(String json, String taskId) {
        try {
            return JsonUtil.fromJson(json, Task.class);
        } catch (JsonProcessingException ex) {
            throw new TaskStoreException("Could not deserialize task " + taskId, taskId, ex);
        }
    }

    private static String stateName(Task task) {
        return task.status() == null || task.status().state() == null ? null : task.status().state().name();
    }

    private static Instant statusTimestamp(Task task) {
        TaskStatus s = task.status();
        OffsetDateTime timestamp = s == null ? null : s.timestamp();
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static long pageTimestampEpochMilli(Task task) {
        Instant timestamp = statusTimestamp(task);
        return timestamp == null ? NULL_STATUS_SORT_TIMESTAMP
                : timestamp.toEpochMilli();
    }

    private static Long statusEpochSecond(Task task) {
        Instant timestamp = statusTimestamp(task);
        return timestamp == null ? null : timestamp.getEpochSecond();
    }

    private static Integer statusNanosecond(Task task) {
        Instant timestamp = statusTimestamp(task);
        return timestamp == null ? null : timestamp.getNano();
    }

    private static Task transform(Task task, int historyLength, boolean includeArtifacts) {
        List<org.a2aproject.sdk.spec.Message> history = task.history() == null ? List.of() : task.history();
        if (historyLength >= 0 && history.size() > historyLength) {
            history = history.subList(history.size() - historyLength, history.size());
        }
        return Task.builder(task).history(history)
                .artifacts(includeArtifacts ? task.artifacts() : List.of()).build();
    }

    private static String encodeCursor(Object[] row) {
        long timestampEpochMilli = (Long) row[2];
        Instant timestamp = timestampEpochMilli == NULL_STATUS_SORT_TIMESTAMP
                ? NULL_STATUS_SORT_TOKEN_TIMESTAMP : Instant.ofEpochMilli(timestampEpochMilli);
        return new PageToken(timestamp, (String) row[0]).toString();
    }

    private static Cursor decodeCursor(String token) {
        if (token == null || token.isBlank()) return null;
        try {
            PageToken pageToken = PageToken.fromString(token);
            if (pageToken == null) return null;
            long timestampEpochMilli = pageToken.timestamp().equals(NULL_STATUS_SORT_TOKEN_TIMESTAMP)
                    ? NULL_STATUS_SORT_TIMESTAMP : pageToken.timestamp().toEpochMilli();
            return new Cursor(timestampEpochMilli, pageToken.id());
        } catch (RuntimeException ex) {
            throw new TaskStoreException("Invalid task list page token", ex);
        }
    }

    private ReentrantLock lockFor(String taskId) {
        return taskLocks[(taskId.hashCode() & Integer.MAX_VALUE) % taskLocks.length];
    }

    private static TaskStoreException storageFailure(String operation, String taskId, RuntimeException cause) {
        if (cause instanceof TaskStoreException taskStoreException) return taskStoreException;
        String message = "Could not " + operation + " task" + (taskId == null ? "" : " " + taskId);
        return taskId == null ? new TaskStoreException(message, cause)
                : new TaskStoreException(message, taskId, cause);
    }

    private static Long finalizedAtEpochMilli(Task task, Long existingFinalizedAtEpochMilli) {
        if (existingFinalizedAtEpochMilli != null) return existingFinalizedAtEpochMilli;
        TaskStatus s = task.status();
        if (s == null || s.state() == null || !s.state().isFinal()) return null;
        return Instant.now().toEpochMilli();
    }

    private record Cursor(long timestampEpochMilli, String taskId) { }
}
