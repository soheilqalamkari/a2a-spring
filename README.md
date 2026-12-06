# A2A Spring Boot

A community-maintained Spring Boot integration for the [official A2A Java SDK](https://github.com/a2aproject/a2a-java), now listed in the SDK's [server integrations](https://github.com/a2aproject/a2a-java/blob/main/docs/content/dev/server.md#server-integrations).

This project provides the foundation for running an A2A agent in a Spring Boot application. It keeps protocol behavior in the official SDK and focuses on Spring Boot conventions: auto-configuration, typed properties, dependency injection, and transport adapters.

> **Runtime security notice:** CVE-2026-114938 (Java4Shell) is fixed by updating the Java runtime. The Spring starter does not bundle the JDK. See the [runtime guidance](docs/compatibility.md#runtime-security-cve-2026-114938-java4shell) and install the fixed build from your Java vendor.

## Current status

The integration is listed in the A2A Java SDK ecosystem. Release [`0.2.0`](https://github.com/soheilqalamkari/a2a-spring/releases/tag/v0.2.0) is available from [Maven Central](https://central.sonatype.com/artifact/io.github.soheilqalamkari/a2a-spring-boot-starter-web/0.2.0) as `io.github.soheilqalamkari:a2a-spring-boot-starter-web:0.2.0` and provides:

- `a2a-spring-core` with typed properties and Spring `Environment` configuration;
- `a2a-spring-boot-autoconfigure` with agent-card and executor discovery;
- `a2a-spring-boot-starter` for application dependencies;
- `a2a-spring-boot-starter-web` with Spring MVC JSON-RPC hosting;
- `a2a-spring-boot-starter-observability`, an optional Micrometer and Actuator integration for bounded-cardinality request, task, and SSE metrics, available on the 0.3.0-SNAPSHOT development line;
- `a2a-spring-boot-starter-security`, an optional adapter for mapping authenticated request principals into the SDK context, available on the 0.3.0-SNAPSHOT development line (not included by the web starter);
- runnable `samples/hello-world` and `samples/tutorial-help-desk` applications.

The web starter supports Spring MVC with JSON-RPC at `POST /a2a`, Agent
Card discovery at `GET /.well-known/agent-card.json`, and SSE for streaming
methods. The Agent Card advertises only JSON-RPC. Push-notification
configuration APIs are provided by the SDK, but delivery is disabled unless
the application supplies a `PushNotificationSender` and explicitly enables
the feature. The official `AbstractA2AServerTest` passes all 54 cases on the
current development branch. The latest MUST-level JSON-RPC TCK report, generated
with SDK 1.5.1.Final, shows 66 MUST requirements passing, 25 skipped, 17 not
tested, and 7 pending manual verification. This is partial evidence, not full
TCK conformance. Tests using the official Java client are included; see
[TCK conformance](docs/tck.md) for verified results, scope, and remaining
requirements.

The 0.3.0-SNAPSHOT development line includes the optional
`a2a-spring-boot-starter-data-jpa` task-store module. It is separate from the
web starter, leaves the in-memory default unchanged, and writes only to an
application-migrated `a2a_spring_task` table. Hibernate schema handling must
be explicitly set to `none` or `validate`; unsafe settings are rejected before
JPA initializes, and the adapter does not create, alter, or drop tables. This
development module is not included in the published 0.2.0 artifacts. Its
contract suite passes against pinned H2, PostgreSQL, MySQL, Oracle XE, and SQL
Server versions in CI. See the [JPA task-store guide](docs/jpa-task-store.md)
for the exact database and driver versions, migration coverage, and durability
limits. The 0.3.0-SNAPSHOT modules are not yet published to Maven Central.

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

```xml
<dependency>
  <groupId>io.github.soheilqalamkari</groupId>
  <artifactId>a2a-spring-boot-starter-web</artifactId>
  <version>0.2.0</version>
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

The starter uses in-memory task and queue implementations by default. Replace
the SDK `TaskStore`, `TaskStateProvider`, `QueueManager`,
`PushNotificationConfigStore`, or `PushNotificationSender` with Spring beans
when an application needs custom storage or delivery. Push notifications stay
disabled by default. Enabling the property also requires an application-provided
`PushNotificationSender`; startup fails if delivery is enabled without one.

## Build

Requires Java 17+ and Maven 3.9+. Release `0.2.0` is available from Maven Central; no local build or repository setup is required for consumers.

## Project direction

See the [release roadmap](docs/release-roadmap.md) for milestone scope and
release gates. The first stable release targets Spring MVC with JSON-RPC and
SSE; WebFlux, additional transports, and Spring AI are later, separate
increments.

## Project status and relationship to A2A Java

The A2A Java maintainers accepted [PR #1201](https://github.com/a2aproject/a2a-java/pull/1201), adding this project to the SDK's server integration list. This is a community integration developed and maintained in this repository. The listing does not transfer the repository to the A2A organization, make this code part of the `a2a-java` codebase, or imply that the A2A project maintains or endorses this repository.

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to propose changes. Contributions are welcome through pull requests and are reviewed by the repository maintainer.
