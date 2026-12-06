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
recovery. Reference migrations are provided under `docs/migrations/` for the
verified engines. The adapter never runs those scripts itself.

## Storage behavior

Each complete SDK task snapshot is serialized using the official SDK's
`JsonUtil` so polymorphic protocol parts use the same JSON representation as
the server transport. The snapshot is committed in a Spring transaction
before `save` returns.
The adapter stores snapshots in its own `a2a_spring_task` table, with separate
indexed columns for task ID, context, state, exact status epoch seconds and
nanoseconds, and numeric epoch-millisecond pagination and finalization times.
Numeric time columns avoid vendor-specific timezone types and timestamp range
limits while keeping pagination precision consistent across databases. Queries
use indexed filters, exact filtered totals, and SDK-compatible keyset pagination.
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

The JPA module is designed for common relational databases. The current
container-backed compatibility matrix runs the same storage and server-contract
suite against these pinned database images and JDBC drivers:

| Database | Test image/version | JDBC driver |
| --- | --- | --- |
| H2 | 2.3.232 | H2 2.3.232 |
| PostgreSQL | 16.15 | PostgreSQL JDBC 42.7.9 |
| MySQL | 8.4.7 | MySQL Connector/J 9.7.0 |
| Oracle XE | 21-slim-faststart | Oracle JDBC `ojdbc11` 23.9.0.25.07 |
| SQL Server | 2022-CU14-ubuntu-22.04 | Microsoft JDBC 12.10.1.jre11 |

The suite also runs on Spring Boot 3.5.6, Hibernate ORM 6.6.29.Final,
Testcontainers 1.21.4, and Java 17 in CI. The connector drivers and
Testcontainers modules are test-scoped; applications supply their own driver.
Do not treat untested database products or versions as part of this matrix.

The migrations for H2 and PostgreSQL preserve installations that already
applied V1: apply V2 after V1 to add and backfill the numeric time columns.
V2 retains the old timestamp columns and all task rows; it replaces only the
adapter-owned indexes so queries use the new numeric sort keys. Oracle, MySQL,
and SQL Server have vendor-specific initial V1 scripts. Every script remains
application-managed. For other engines, create equivalent native large-string
and numeric columns and validate the schema before enabling the adapter.

Run the complete project verification, including both database-backed
`AbstractA2AServerTest` contracts, with:

```bash
mvn --batch-mode --no-transfer-progress verify
```

The same 66 storage and `AbstractA2AServerTest` cases run against each database
in CI, plus two startup schema-safety tests. Container-backed database checks
require Docker and intentionally fail when the required database cannot start;
they are not skipped when Docker is unavailable.
