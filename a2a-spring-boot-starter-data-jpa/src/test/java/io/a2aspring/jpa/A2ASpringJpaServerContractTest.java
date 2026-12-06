package io.a2aspring.jpa;

import jakarta.persistence.EntityManager;
import org.a2aproject.sdk.server.tasks.TaskStoreException;
import org.a2aproject.sdk.server.tasks.TaskStore;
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
