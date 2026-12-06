# A2A Java SDK JPA Store Integration Evaluation

## Scope

This note evaluates whether the official A2A Java SDK `1.5.1.Final`
`JpaDatabaseTaskStore` can be used as the persistence implementation in a
Spring Boot application without running a CDI container or depending on
private SDK internals. This document records the implementation choice for
the optional adapter in the 0.3.0 development line.

The storage behavior and compatibility requirements are defined in the
[task-store contract](task-store-contract.md), merged in PR #49. The
implementation is tracked by [issue #50](https://github.com/soheilqalamkari/a2a-spring/issues/50)
and submitted in [PR #58](https://github.com/soheilqalamkari/a2a-spring/pull/58).

## Findings

The SDK extra is a Jakarta EE/CDI-managed store, not a container-neutral JPA
class that Spring can register as an ordinary bean:

- `JpaDatabaseTaskStore` is annotated with CDI `@ApplicationScoped`,
  `@Alternative`, and `@Priority`.
- It receives its `EntityManager` through `@PersistenceContext` for a named
  `a2a-java` persistence unit. Its README configures that unit as JTA.
- It injects CDI `Event<TaskFinalizedEvent>`, `A2AConfigProvider`, and
  `Instance<TaskAuthorizationProvider>`. Its constructor calls the SDK's
  `CdiUtils.getIfResolvable`, and initialization reads configuration in
  `@PostConstruct`.
- Store operations use Jakarta `@Transactional`. The module depends on CDI,
  Jakarta Inject, Persistence, and Transaction APIs and documents Quarkus and
  Jakarta EE deployment, not Spring Boot auto-configuration.

Spring Boot can manage JPA and transactions, but that alone does not provide
the CDI event bus, CDI `Instance` resolution, CDI alternative selection, or
the SDK's CDI initialization path. Constructing the class directly would
leave required private injected fields unset. Integrating a CDI container
could supply those services, but would add a second component model and
require a documented CDI/JTA deployment configuration; it is not a
Spring-native drop-in.

## Outcome

The SDK JPA extra cannot be reused as-is without CDI support. The chosen
integration is a separate Spring-managed adapter implementing the public
`TaskStore` and `TaskStateProvider` interfaces. It uses Spring transactions,
the SDK's public `JsonUtil` for task serialization, and JPA entities local to
this optional module. It does not import CDI APIs or SDK-private persistence
internals. Database queries and indexed denormalized columns implement the
adapter's filtering and pagination; authorization uses the SDK's default
bounded `listAuthorized` fallback.

The adapter remains optional and separate from the web starter; in-memory
storage remains the default. Application-owned migrations are required, and
startup rejects unsafe Hibernate schema settings before JPA initialization.
The JPA guide documents serialization upgrade responsibility, restart
behavior, retention/backup ownership, and the boundary between persisted task
records and non-persisted queues, event-bus state, push delivery, and SSE
connections. The adapter is not released until the linked PR is reviewed and
merged.

## References

- [Pinned `JpaDatabaseTaskStore` source](https://github.com/a2aproject/a2a-java/blob/v1.5.1.Final/extras/task-store-database-jpa/src/main/java/org/a2aproject/sdk/extras/taskstore/database/jpa/JpaDatabaseTaskStore.java)
- [Pinned JPA extra README](https://github.com/a2aproject/a2a-java/blob/v1.5.1.Final/extras/task-store-database-jpa/README.md)
- [Pinned JPA extra Maven module](https://github.com/a2aproject/a2a-java/blob/v1.5.1.Final/extras/task-store-database-jpa/pom.xml)
- [Spring task-store contract proposal, PR #49](https://github.com/soheilqalamkari/a2a-spring/pull/49)
- [Spring JPA adapter issue #50](https://github.com/soheilqalamkari/a2a-spring/issues/50)
