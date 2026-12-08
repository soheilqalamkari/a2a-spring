# A2A Spring Boot

A community-maintained Spring Boot integration for the [official A2A Java SDK](https://github.com/a2aproject/a2a-java), listed in the SDK's [server integrations](https://github.com/a2aproject/a2a-java/blob/main/docs/content/dev/server.md#server-integrations).

This project provides the foundation for running an A2A agent in a Spring Boot application. It keeps protocol behavior in the official SDK and focuses on Spring Boot conventions: auto-configuration, typed properties, dependency injection, and transport adapters.

> **Runtime security notice:** CVE-2026-114938 (Java4Shell) is fixed by updating the Java runtime. The Spring starter does not bundle the JDK. See the [runtime guidance](docs/compatibility.md#runtime-security-cve-2026-114938-java4shell) and install the fixed build from your Java vendor.

## Current status

[A2A Spring 0.3.0](https://github.com/soheilqalamkari/a2a-spring/releases/tag/v0.3.0) is released and available from Maven Central. The primary web starter is `io.github.soheilqalamkari:a2a-spring-boot-starter-web:0.3.0`. The release also includes these optional modules:

- `a2a-spring-core` with typed properties and Spring `Environment` configuration;
- `a2a-spring-boot-autoconfigure` with Agent Card and executor discovery;
- `a2a-spring-boot-starter` for application dependencies;
- `a2a-spring-boot-starter-web` with Spring MVC JSON-RPC hosting;
- `a2a-spring-boot-starter-data-jpa` for the optional JPA task store;
- `a2a-spring-boot-starter-security` for optional authenticated-principal mapping and SDK task authorization integration;
- `a2a-spring-boot-starter-observability` for optional Micrometer and Actuator metrics;
- runnable `samples/hello-world` and `samples/tutorial-help-desk` applications.

The web starter supports Spring MVC with JSON-RPC at `POST /a2a`, Agent Card discovery at `GET /.well-known/agent-card.json`, and SSE streaming. The Agent Card advertises only JSON-RPC. Push-notification configuration APIs are provided by the SDK, but delivery is disabled unless the application supplies a `PushNotificationSender` and explicitly enables the feature.

All 54 cases in the official `AbstractA2AServerTest` contract pass. The latest MUST-level JSON-RPC TCK report, generated with SDK 1.5.1.Final, shows 66 MUST requirements passing, 25 skipped, 17 not tested, and 7 pending manual verification. This is partial evidence, not full TCK conformance. See [TCK conformance](docs/tck.md) for verified results, scope, and remaining requirements.

The optional JPA task store writes task snapshots to an application-migrated `a2a_spring_task` table and leaves the web starter's in-memory default unchanged. Hibernate schema handling must be explicitly set to `none` or `validate`; unsafe settings are rejected before JPA initializes, and the adapter does not create, alter, or drop tables. The adapter does not resume agent execution or persist queues, event-bus state, push delivery, or SSE subscriptions after restart. Its contract suite passes against pinned H2, PostgreSQL, MySQL, Oracle XE, and SQL Server versions in CI. See the [JPA task-store guide](docs/jpa-task-store.md) for exact versions, migration coverage, and durability limits.

Documentation:

- [Getting started](docs/getting-started.md)
- [Configuration](docs/configuration.md)
- [Metrics and observability](docs/observability.md)
- [Security integration](docs/security.md)
- [Optional JPA task store](docs/jpa-task-store.md)
- [Server behavior](docs/server.md)
- [Compatibility](docs/compatibility.md)
- [TCK conformance](docs/tck.md)
- [Release roadmap](docs/release-roadmap.md)
- [Release process](docs/releasing.md)
- [Project and upstream status](docs/maintainer-proposal.md)
- [Upstream integration listing](docs/upstream-submission.md)
- [Development workflow](docs/development-workflow.md)

## Quick start

Add the web starter:

```xml
<dependency>
  <groupId>io.github.soheilqalamkari</groupId>
  <artifactId>a2a-spring-boot-starter-web</artifactId>
  <version>0.3.0</version>
</dependency>
```

Register an official SDK `AgentExecutor` as a Spring bean:

```java
@Component
class MyAgent implements AgentExecutor {
    @Override
    public void execute(RequestContext context, AgentEmitter emitter) {
        if (context.getTask() == null) emitter.submit();
        emitter.startWork();
        emitter.addArtifact(List.of(new TextPart("Hello from Spring")));
        emitter.complete();
    }
}
```

Configure it with standard Spring configuration:

```yaml
a2a:
  agent:
    name: weather-agent
    description: Provides weather information
    version: 1.0.0
    url: http://localhost:8080/a2a
  server:
    enabled: true
    transport: JSONRPC
    push-notifications-enabled: false
```

The starter uses in-memory task and queue implementations by default. Replace the SDK `TaskStore`, `TaskStateProvider`, `QueueManager`, `PushNotificationConfigStore`, or `PushNotificationSender` with Spring beans when an application needs custom storage or delivery. Push notifications stay disabled by default. Enabling the property also requires an application-provided `PushNotificationSender`; startup fails if delivery is enabled without one.

## Build

Requires Java 17+ and Maven 3.9+. Release 0.3.0 is available from Maven Central; consumers do not need a local build or repository setup.

## Project direction

See the [release roadmap](docs/release-roadmap.md) for milestone scope and release gates. Version 0.3.0 adds the optional JPA, Spring Security, and observability modules. The 1.0.0 milestone targets a stable Spring MVC integration; WebFlux, additional transports, and Spring AI remain separate future work.

## Project status and relationship to A2A Java

The A2A Java maintainers accepted [PR #1201](https://github.com/a2aproject/a2a-java/pull/1201), adding this project to the SDK's server integration list. This is a community integration developed and maintained in this repository. The listing does not transfer the repository to the A2A organization, make this code part of the `a2a-java` codebase, or imply that the A2A project maintains or endorses this repository.

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to propose changes. Contributions are welcome through pull requests and are reviewed by the repository maintainer.
