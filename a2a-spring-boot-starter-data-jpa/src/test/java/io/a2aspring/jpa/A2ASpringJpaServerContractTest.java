package io.a2aspring.jpa;

import jakarta.persistence.EntityManager;
import org.a2aproject.sdk.server.tasks.TaskStoreException;
import org.a2aproject.sdk.server.tasks.TaskStore;
import org.a2aproject.sdk.server.ServerCallContext;
import org.a2aproject.sdk.server.auth.TaskAuthorizationProvider;
import org.a2aproject.sdk.server.auth.TaskOperation;
import org.a2aproject.sdk.spec.Task;
import org.a2aproject.sdk.spec.TaskState;
import org.a2aproject.sdk.spec.TaskStatus;
import org.a2aproject.sdk.spec.ListTasksParams;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.annotation.DirtiesContext;
import io.a2aspring.web.A2ASpringAbstractServerTest;
import java.time.OffsetDateTime;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

@TestPropertySource(properties = {
        "a2a.task-store.jpa.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/a2a-task-schema.sql",
        "spring.datasource.url=jdbc:h2:mem:a2a-jpa-contract;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class A2ASpringJpaServerContractTest extends A2ASpringAbstractServerTest {
    @Autowired TaskStore taskStore;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired EntityManager entityManager;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void persistsCompleteTaskSnapshotAndDeletesIt() {
        Task task = Task.builder().id("jpa-roundtrip").contextId("context-roundtrip")
                .status(new TaskStatus(TaskState.TASK_STATE_COMPLETED, null, OffsetDateTime.now()))
                .history(List.of()).artifacts(List.of()).metadata(Map.of("source", "test")).build();
        taskStore.save(task, false);
        assertEquals(task, taskStore.get(task.id()));
        taskStore.delete(task.id());
        assertNull(taskStore.get(task.id()));
    }

    @Test
    void persistsSnapshotsLargerThanCommonVarcharLimits() {
        String largeValue = "payload".repeat(30_000);
        Task task = Task.builder().id("jpa-large-snapshot").contextId("context-large-snapshot")
                .status(new TaskStatus(TaskState.TASK_STATE_WORKING, null, OffsetDateTime.now()))
                .history(List.of()).artifacts(List.of()).metadata(Map.of("payload", largeValue)).build();
        taskStore.save(task, false);
        assertEquals(largeValue, taskStore.get(task.id()).metadata().get("payload"));
        taskStore.delete(task.id());
    }

    @Test
    void paginatesTasksWithEqualStatusTimestampsUsingPortableNumericSortKeys() {
        OffsetDateTime sharedTimestamp = OffsetDateTime.ofInstant(
                Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        Task first = Task.builder().id("jpa-equal-time-a").contextId("context-equal-time")
                .status(new TaskStatus(TaskState.TASK_STATE_WORKING, null, sharedTimestamp)).build();
        Task second = Task.builder().id("jpa-equal-time-b").contextId("context-equal-time")
                .status(new TaskStatus(TaskState.TASK_STATE_WORKING, null, sharedTimestamp)).build();
        taskStore.save(second, false);
        taskStore.save(first, false);
        try {
            var firstPage = taskStore.list(ListTasksParams.builder()
                    .contextId("context-equal-time").pageSize(1).build(), null);
            assertEquals(List.of(first.id()), firstPage.tasks().stream().map(Task::id).toList());
            assertNotNull(firstPage.nextPageToken());
            var secondPage = taskStore.list(ListTasksParams.builder()
                    .contextId("context-equal-time").pageSize(1).pageToken(firstPage.nextPageToken()).build(), null);
            assertEquals(List.of(second.id()), secondPage.tasks().stream().map(Task::id).toList());
            assertNull(secondPage.nextPageToken());
        } finally {
            taskStore.delete(first.id());
            taskStore.delete(second.id());
        }
    }

    @Test
    void leavesUnrelatedApplicationSchemaAndRowsUntouched() {
        assertEquals("leave-this-row-alone", jdbcTemplate.queryForObject(
                "select marker from application_record where id = 1", String.class));
        assertEquals("application-jpa-entity-is-still-managed",
                entityManager.find(io.a2aspring.web.ApplicationOwnedEntity.class, 1L).getPayload());
        taskStore.save(Task.builder().id("jpa-schema-isolation").contextId("context-schema-isolation").status(
                new TaskStatus(TaskState.TASK_STATE_WORKING)).build(), false);
        assertEquals("leave-this-row-alone", jdbcTemplate.queryForObject(
                "select marker from application_record where id = 1", String.class));
        taskStore.delete("jpa-schema-isolation");
    }

    @Test
    void keepsStateQueriesConsistentWithPersistedTask() {
        Task task = Task.builder().id("jpa-state").contextId("context-state")
                .status(new TaskStatus(TaskState.TASK_STATE_WORKING, null, OffsetDateTime.now())).build();
        taskStore.save(task, false);
        var stateProvider = (org.a2aproject.sdk.server.tasks.TaskStateProvider) taskStore;
        assertTrue(stateProvider.isTaskActive(task.id()));
        assertFalse(stateProvider.isTaskFinalized(task.id()));
        assertFalse(stateProvider.isTaskActive("missing-task"));
        assertFalse(stateProvider.isTaskFinalized("missing-task"));
        taskStore.delete(task.id());
    }

    @Test
    void keepsRecentlyFinalizedTasksActiveDuringTheReplicationGracePeriod() {
        Task task = Task.builder().id("jpa-finalized-grace").contextId("context-finalized-grace")
                .status(new TaskStatus(TaskState.TASK_STATE_COMPLETED, null, OffsetDateTime.now())).build();
        taskStore.save(task, false);

        var stateProvider = (org.a2aproject.sdk.server.tasks.TaskStateProvider) taskStore;
        assertTrue(stateProvider.isTaskActive(task.id()));
        assertTrue(stateProvider.isTaskFinalized(task.id()));

        Long firstFinalizedAt = jdbcTemplate.queryForObject(
                "select finalized_at_epoch_milli from a2a_spring_task where task_id = ?", Long.class, task.id());
        Task repeatedFinalSnapshot = Task.builder(task).metadata(Map.of("repeat", true)).build();
        taskStore.save(repeatedFinalSnapshot, true);
        assertEquals(firstFinalizedAt, jdbcTemplate.queryForObject(
                "select finalized_at_epoch_milli from a2a_spring_task where task_id = ?", Long.class, task.id()));

        jdbcTemplate.update("update a2a_spring_task set finalized_at_epoch_milli = ? where task_id = ?",
                Instant.now().minusSeconds(16).toEpochMilli(), task.id());
        assertFalse(stateProvider.isTaskActive(task.id()));
        assertTrue(stateProvider.isTaskFinalized(task.id()));

        SpringJpaTaskStore zeroGraceStore = new SpringJpaTaskStore(entityManager, transactionManager, 0);
        assertFalse(zeroGraceStore.isTaskActive(task.id()));
        taskStore.delete(task.id());
    }

    @Test
    void rejectsNegativeReplicationGracePeriods() {
        assertThrows(IllegalArgumentException.class,
                () -> new SpringJpaTaskStore(entityManager, transactionManager, -1));
    }

    @Test
    void filtersAuthorizedTasksBeforePaginationAndCountsTheFullAuthorizedSet() {
        List<Task> tasks = List.of(
                testTask("jpa-auth-hidden", "context-auth"),
                testTask("jpa-auth-visible-1", "context-auth"),
                testTask("jpa-auth-visible-2", "context-auth"));
        tasks.forEach(task -> taskStore.save(task, false));
        TaskAuthorizationProvider provider = new TaskAuthorizationProvider() {
            @Override
            public boolean checkRead(ServerCallContext context, String taskId, TaskOperation operation) {
                return taskId.startsWith("jpa-auth-visible-");
            }

            @Override public boolean checkWrite(ServerCallContext context, String taskId, TaskOperation operation) { return true; }
            @Override public boolean checkCreate(ServerCallContext context, TaskOperation operation) { return true; }
            @Override public boolean isTaskRecorded(String taskId) { return true; }
            @Override public void recordOwnership(ServerCallContext context, String taskId, TaskOperation operation) { }
        };
        ServerCallContext context = new ServerCallContext(null, Map.of(), Set.of());

        try {
            var first = taskStore.listAuthorized(ListTasksParams.builder()
                    .contextId("context-auth").pageSize(1).build(), context, provider);
            assertEquals(2, first.totalSize());
            assertEquals(1, first.pageSize());
            assertTrue(first.tasks().get(0).id().startsWith("jpa-auth-visible-"));
            assertNotNull(first.nextPageToken());

            var second = taskStore.listAuthorized(ListTasksParams.builder()
                    .contextId("context-auth").pageSize(1).pageToken(first.nextPageToken()).build(), context, provider);
            assertEquals(2, second.totalSize());
            assertEquals(1, second.pageSize());
            assertTrue(second.tasks().get(0).id().startsWith("jpa-auth-visible-"));
            assertNotEquals(first.tasks().get(0).id(), second.tasks().get(0).id());
        } finally {
            tasks.forEach(task -> taskStore.delete(task.id()));
        }
    }

    private static Task testTask(String id, String contextId) {
        return Task.builder().id(id).contextId(contextId)
                .status(new TaskStatus(TaskState.TASK_STATE_WORKING, null, OffsetDateTime.now())).build();
    }

    @Test
    void serializesConcurrentUpdatesToTheSameTask() throws Exception {
        int writers = 12;
        var executor = Executors.newFixedThreadPool(writers);
        var ready = new CountDownLatch(writers);
        var start = new CountDownLatch(1);
        try {
            var writes = java.util.stream.IntStream.range(0, writers).mapToObj(index -> executor.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                Task update = Task.builder().id("jpa-concurrent-task").contextId("context-concurrent")
                        .status(new TaskStatus(TaskState.TASK_STATE_WORKING, null, OffsetDateTime.now()))
                        .metadata(Map.of("writer", index)).build();
                taskStore.save(update, false);
                return null;
            })).toList();
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (var write : writes) write.get(10, TimeUnit.SECONDS);
            Task saved = taskStore.get("jpa-concurrent-task");
            assertNotNull(saved);
            assertTrue(((Number) saved.metadata().get("writer")).intValue() >= 0);
        } finally {
            executor.shutdownNow();
            taskStore.delete("jpa-concurrent-task");
        }
    }

    @Test
    void aReinitializedStoreReadsPreviouslyCommittedTasks() {
        Task task = Task.builder().id("jpa-reinitialized-store").contextId("context-restart")
                .status(new TaskStatus(TaskState.TASK_STATE_WORKING)).metadata(Map.of("durable", true)).build();
        taskStore.save(task, false);
        SpringJpaTaskStore reinitialized = new SpringJpaTaskStore(entityManager, transactionManager);
        assertEquals(task, reinitialized.get(task.id()));
        reinitialized.delete(task.id());
    }

    @Test
    void reportsDatabaseWriteFailuresThroughTheSdkException() {
        String tooLongId = "t".repeat(300);
        Task invalid = Task.builder().id(tooLongId).contextId("context-invalid")
                .status(new TaskStatus(TaskState.TASK_STATE_WORKING)).build();
        TaskStoreException failure = assertThrows(TaskStoreException.class, () -> taskStore.save(invalid, false));
        assertNotNull(failure.getCause());
    }

    @Test
    void filtersByStatusTimestampAtNanosecondPrecision() {
        Instant taskInstant = Instant.parse("2026-01-01T00:00:00.123456789Z");
        Task task = Task.builder().id("jpa-nanosecond-filter").contextId("context-nanosecond")
                .status(new TaskStatus(TaskState.TASK_STATE_WORKING, null,
                        OffsetDateTime.ofInstant(taskInstant, ZoneOffset.UTC))).build();
        taskStore.save(task, false);

        var result = taskStore.list(ListTasksParams.builder()
                .contextId("context-nanosecond")
                .statusTimestampAfter(taskInstant.minusNanos(1))
                .build(), null);
        assertEquals(List.of(task.id()), result.tasks().stream().map(Task::id).toList());
        taskStore.delete(task.id());
    }
}
