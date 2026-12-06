# Optional JPA task store

`a2a-spring-boot-starter-data-jpa` adds an opt-in Spring-managed implementation
of the A2A SDK `TaskStore` and `TaskStateProvider`. It is a separate artifact;
adding the web starter alone does not add JPA, Hibernate, JDBC drivers, or a
relational database. The web starter keeps its in-memory store by default.

## Enable it

Add the JPA starter and a database driver supported by your application:

```xml
<dependency>
  <groupId>io.github.soheilqalamkari</groupId>
  <artifactId>a2a-spring-boot-starter-data-jpa</artifactId>
  <version>0.3.0-SNAPSHOT</version>
</dependency>
```

Apply the migration using the application's schema migration tool, then set:

```yaml
a2a:
  task-store:
    jpa:
      enabled: true
spring:
  jpa:
    hibernate:
      ddl-auto: validate
```

The adapter rejects unsafe Hibernate schema settings before JPA initializes its
`EntityManagerFactory`, including settings supplied later through Spring's
`@PropertySource`. Hibernate schema handling must be explicitly set to `none`
or `validate`; schema generation and `spring.jpa.generate-ddl` must be disabled.
The adapter never creates, updates, or drops tables. The application owns
database selection, credentials, migration execution, backup, retention, and
recovery. Reference initial migrations are provided for H2 and PostgreSQL
under `docs/migrations/`.

## Storage behavior

Each complete SDK task snapshot is serialized using the official SDK's
`JsonUtil` so polymorphic protocol parts use the same JSON representation as
the server transport. The snapshot is committed in a Spring transaction
before `save` returns.
The adapter stores snapshots in its own `a2a_spring_task` table, with separate
indexed columns for task ID, context, state, exact status epoch seconds and
nanoseconds, and a millisecond precision pagination timestamp. Queries use
indexed filters, exact filtered totals, and SDK-compatible keyset pagination.
The stored JSON
preserves SDK task fields such as status, artifacts, history, and metadata.

`TaskStateProvider.isTaskActive` follows the SDK JPA store's replication grace
period behavior. Non-final tasks are active; final tasks remain active for 15
seconds after the adapter first persists their final state, by default. The
period can be changed with `a2a.replication.grace-period-seconds` and may be
set to `0` to disable the grace window. Repeated final snapshots preserve the
original finalization instant. `isTaskFinalized` reports a final task
immediately, independent of this grace period.

Same-task updates are serialized within one application instance and protected
by JPA optimistic versioning across instances. A concurrent cross-instance
update may fail with an SDK `TaskStoreException`; callers should retry the
whole SDK operation only when their application can safely do so. Persistence
errors are propagated, and a successful `save` means the transaction committed.

The adapter does not store tenant identity and does not claim tenant isolation.
SDK authorization-aware listing remains available through the `TaskStore`
default authorization fallback. Queue state, event-bus state, push delivery,
and active SSE subscriptions are not persisted. A task row that was non-final
at shutdown is only historical task state; agent execution does not resume after
restart. Existing rows remain readable only while the stored JSON is compatible
with the SDK model used by the application; back up data and test SDK upgrades
against representative snapshots before upgrading.

## Database support and verification

The initial integration suite targets H2 and PostgreSQL. Other JDBC databases
and Hibernate versions are application-selectable but are not part of the
verified support matrix until CI coverage is added. Do not copy the reference
migration blindly to another database; adapt its timestamp and text column
syntax, retain the named indexes, and validate it with your migration and JPA
provider.

Run the complete project verification, including both database-backed
`AbstractA2AServerTest` contracts, with:

```bash
mvn --batch-mode --no-transfer-progress verify
```

The full reactor `verify` passed on Java 17.0.18 (the CI runtime) and Java 25;
all modules compile with `--release 17`. The database matrix used Spring Boot
3.5.6, A2A Java SDK 1.5.1.Final, Hibernate ORM 6.6.29.Final, H2 2.3.232,
PostgreSQL 16.15, PostgreSQL JDBC 42.7.9, and Testcontainers 1.21.3. The JPA
contract/storage suite passed 64 tests on each database, and two startup safety
tests passed. The PostgreSQL contract test requires Docker. PostgreSQL and H2
contract classes are separate so each database has independent application
context and schema lifecycle.
