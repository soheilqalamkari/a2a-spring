# A2A Spring Release Roadmap

This roadmap defines release gates for the Spring community integration. It
uses outcomes rather than calendar dates so releases can be tied to verified
readiness and maintainer capacity.

## Positioning

`a2a-spring` integrates the official A2A Java SDK with Spring Boot conventions:
auto-configuration, typed properties, dependency injection, and Spring web
adapters. Protocol behavior remains in the official SDK. Quarkus currently
provides reference implementations for JSON-RPC, HTTP+JSON, and gRPC, while
the Jakarta EE integration targets Jakarta EE Web Profile runtimes. Spring
will first make one transport reliable and idiomatic, then expand based on
community demand.

The upstream integration guide asks for usage instructions and ideally a
sample, tests extending `AbstractA2AServerTest`, visible TCK results, and
Maven Central publication where possible. See the
[official integration guide](https://github.com/a2aproject/a2a-java/blob/main/CONTRIBUTING_INTEGRATIONS.md).

## Release milestones

### 0.1.x — Community preview

The current line is an early preview, not a stable release.

- Supported baseline: Java 17+, Spring Boot 3.5.x, and A2A Java SDK
  1.5.1.Final.
- Supported server path: Spring MVC, JSON-RPC, Agent Card discovery, and SSE
  streaming.
- Keep the runnable sample, starter instructions, compatibility matrix, and
  known limitations current.
- Advertise only capabilities whose behavior is implemented. Push
  notifications remain disabled unless an application supplies a real sender.
- Verify the current upstream integration-list and PR status before making
  claims about the listing or official project status.

### 0.2.0 — Conformance milestone

**Released:** `0.2.0` was published to Maven Central on 2026-11-16. The [release workflow](https://github.com/soheilqalamkari/a2a-spring/actions/runs/43844344677) completed, and a clean external Spring Boot consumer resolved and packaged the starter from Central. The release source is commit [`e84b430`](https://github.com/soheilqalamkari/a2a-spring/commit/e84b4308cd88bee2c1792ded957f513b7cb9306a). The TCK evidence below remains partial, not full conformance.

- `A2ASpringAbstractServerTest` is enabled and passes all 54 tests against a
  real Spring Boot server on the current development branch.
- Complete the applicable JSON-RPC contract: task lifecycle and history,
  terminal states, errors, streaming order and closure, resubscription, and
  concurrent updates.
- Ensure push-notification capability declarations match tested behavior.
  Either test working delivery or leave the capability disabled and document
  it as unsupported.
- The MUST-level JSON-RPC TCK workflow passed on SDK 1.5.1.Final; its JSON,
  HTML, and JUnit reports are downloadable. The report shows 66 MUST
  requirements passing, 25 skipped, 17 not tested, and 7 pending manual
  verification. This is partial evidence, not full conformance. Keep the SDK,
  Java, Spring Boot, and TCK versions and revision with each report.
- Track remaining skipped and not-tested requirements explicitly; a successful
  workflow exit does not mean every TCK requirement passed.
- `CORE-CAP-004` is conditional on advertising a required extension. The
  baseline sample does not advertise one and continues to skip this check. A
  separate `tck-required-extension` profile exercises the required-extension
  error through a scoped JSON-RPC TCK run, with its own report and a CI
  assertion for `PASS`. This does not change the baseline totals or claim
  support for other extensions or transports.
- The Spring adapter preserves the request's `A2A-Version` in
  `ServerCallContext`, including absent and explicitly empty values. A2A Java
  SDK `1.5.1.Final` includes the merged fix for
  [issue #1294](https://github.com/a2aproject/a2a-java/issues/1294), rejecting
  an unsupported minor version while retaining patch-version compatibility.
  Spring integration tests cover advertised `1.0`, rejected `1.1` and `2.0`,
  accepted patch version `1.0.7`, and absent/empty defaults. These tests
  resolve the version-negotiation gap for the supported JSON-RPC path against
  SDK `1.5.1.Final`. The TCK does not exercise `VER-SERVER-001`, so the claim
  is limited to focused server tests and their CI evidence.

The remaining untested MUST entries are assigned by applicability, rather
than treated as one implementation backlog:

- `VER-CLIENT-001/002` are client requirements owned by the official Java
  client, not this server integration. `VER-SERVER-001` is verified for the
  supported JSON-RPC path by the focused tests above; this does not imply TCK
  coverage.
- `AUTH-TLS-001` is a production deployment requirement; document TLS at the
  deployment boundary. The server guide now documents both Spring Boot TLS
  and trusted edge termination. This is operator guidance; the sample's HTTP
  TCK run does not verify a production deployment, so `AUTH-TLS-001` remains a
  manual deployment check rather than an automated PASS. The 0.3.0 optional
  security module will test
  `AUTH-SERVER-002`, `AUTH-INTASK-001`–`004`, and `AUTH-SCOPE-001`–`003` when
  an application declares authentication requirements or exercises
  authorization-required tasks. These are conditional and are not a claim
  that the unauthenticated sample has passed them.
- `CARD-SIGN-001`–`004` apply only if Agent Card signing is implemented. No
  signing capability is advertised or promised on the current roadmap; add
  it as a separately scoped feature with its own tests before advertising
  signed cards.
- `BIND-EQUIV-001`–`004`, `HTTP_JSON-SVC-001`, and `GRPC-SVC-003` apply only
  when the integration supports those bindings. They remain outside 1.0;
  evaluate them with each transport proposal after 1.0.

### 0.3.0 — Spring production foundations

- Development started from `0.3.0-SNAPSHOT` after the `0.2.0` Central
  release. The security adapter ([issue #40](https://github.com/soheilqalamkari/a2a-spring/issues/40)),
  observability module ([issue #46](https://github.com/soheilqalamkari/a2a-spring/issues/46)),
  JPA task store ([issue #50](https://github.com/soheilqalamkari/a2a-spring/issues/50)),
  and deployment guidance ([issue #51](https://github.com/soheilqalamkari/a2a-spring/issues/51))
  are implemented and merged.
- JPA keeps the web starter's in-memory default, preserves application-owned
  entity scanning, rejects unsafe schema generation, and persists task
  snapshots only. The shared storage and server contract passes against the
  pinned H2, PostgreSQL, MySQL, Oracle XE, and SQL Server matrix. Exact
  database and driver versions, migration behavior, and durability limits are
  in the [JPA guide](jpa-task-store.md).
- Security remains optional and does not install endpoint rules or advertise
  Agent Card security metadata by default. Metrics remain an optional module
  with bounded-cardinality instruments.
- Operational guidance covers authentication, storage replacement,
  graceful shutdown, TLS termination, and deployment configuration.
- The 0.3.0 modules have not yet been published to Maven Central. Remaining
  release work is to reconcile release documentation, run full CI and the
  signed Central preflight, inspect its downloadable bundle, and then publish
  and verify a clean consumer if the preflight passes.

### 1.0.0 — Stable Spring MVC release

- Require the conformance milestone, stable public APIs, compatibility CI,
  complete sample and setup documentation, and a support and upgrade policy.
- Publish signed source and Javadoc artifacts to Maven Central and verify
  resolution in a clean consumer project. If Central publication is blocked,
  provide reproducible build and local-install instructions.
- Keep WebFlux, HTTP+JSON, gRPC, and Spring AI outside the 1.0 release gate.

### Post-1.0 — Expand with demand and upstream alignment

- Add WebFlux as a separate adapter/starter with independent streaming and
  conformance coverage.
- Evaluate HTTP+JSON and gRPC independently; claim transport support only
  after implementation and evidence exist for each.
- Keep Spring AI optional and separate from the core protocol integration.
- Track SDK and protocol evolution through compatibility tests and SDK
  upgrades. Near-term upstream topics include task timelines, backward
  compatible event filtering, messages received during active work, and
  bidirectional streaming. See the
  [A2A protocol roadmap](https://github.com/a2aproject/A2A/blob/main/docs/roadmap.md).

## Release gates and ownership

Every release candidate must pass `mvn verify`, the enabled official server
test contract, and the CI TCK job for the transports and capabilities it
advertises. Update the compatibility matrix, changelog, sample, dependency
coordinates, known limitations, and TCK report link for each release.

The official A2A Java SDK owns protocol behavior. This project owns Spring
auto-configuration, properties, bean replacement, transport adaptation, and
Spring ecosystem integrations.

## Current baseline

Release `0.2.0` is published to Maven Central. The repository is on the
`0.3.0-SNAPSHOT` development line; this is not a published release. The
release workflow completed in [run #1](https://github.com/soheilqalamkari/a2a-spring/actions/runs/43844344677),
and a clean external Spring Boot consumer resolved and packaged
`a2a-spring-boot-starter-web:0.2.0`. The security, observability, JPA, and
deployment foundations are implemented and merged. Issue #50 is complete; the
JPA compatibility matrix covers five relational database products at the
pinned versions in [the JPA guide](jpa-task-store.md). The official abstract
server test contract passes all 54 cases on the web adapter. The MUST-level
JSON-RPC TCK evidence remains partial: 66 passed, 25 skipped, 17 not tested,
and 7 pending manual verification. See [TCK evidence](tck.md); publication
does not imply full protocol conformance.
