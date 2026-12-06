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

The adapter refuses to start when Hibernate schema generation is not explicitly
set to `none` or `validate`. It never creates, updates, or drops tables. The
application owns database selection, credentials, migration execution, backup,
retention, and recovery. Reference initial migrations are provided for H2 and
PostgreSQL under `docs/migrations/`.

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

The recorded environment is Java 25 runtime (all modules compile with
`--release 17`), Spring Boot 3.5.6, A2A Java SDK 1.5.1.Final, Hibernate ORM
6.6.29.Final, H2 2.3.232, PostgreSQL 16.15, PostgreSQL JDBC 42.7.9, and
Testcontainers 1.21.3. The PostgreSQL contract test requires Docker. Build
logs and Surefire XML reports identify the exact test counts; PostgreSQL and
H2 contract classes are separate so each database has independent application
context and schema lifecycle.
