# ADR-001: foundation runtime and reference slice

Date: 18 December 2026. Status: selected; verification is recorded in the decision validation register.

The core uses Java 21, Spring Boot 4.2.0, Spring Modulith 2.2.0, embedded Flowable 8.0.0, Jackson 3, PostgreSQL 19, Flyway and server-rendered Thymeleaf. The existing Maven application remains one deployable while packages expose named `api` interfaces. Architecture tests prevent cross-module implementation access and cycles. Flowable stays exactly 8.0.0; Boot-managed dependencies and the Modulith BOM establish coherent dependency families. The full upstream freshness/SBOM/license gate is still required before production.

The first implemented business fixture is Expense Approval. It starts an exact tenant deployment, chooses an independent sufficient-authority reviewer, persists an expense snapshot and completes its Flowable task atomically with business evidence/outbox using the same Spring transaction. The first slice uses a fixed form and binding; configurable object/form and binding engines remain subsequent work. The local-only bootstrap installs synthetic tenants and fixture releases; it never substitutes for independent production release approval.

Tenant identity comes from OIDC issuer/subject and a live database membership. A session stores only a selected membership identifier; every protected service resolves it again. PostgreSQL context is transaction-local. Queries explicitly constrain tenant/organization/participants and RLS adds defense in depth. Runtime credentials must be non-owner and NOBYPASSRLS; disposable local bootstrap uses an administrative role for schema creation. Production startup rejects privileged runtime roles.

Expense commands lock a tenant authorization guard before rereading membership and current grants. Future membership/grant/delegation mutation commands must acquire the same guard before writing. Initial serialization is deliberately coarse; finer locks require measured contention and revocation-race tests. Command hashes distinguish safe retries from changed-payload reuse; one effective task action is enforced by uniqueness and engine state.

Outbox entries record pending business events. No worker is implemented in this increment, and no success state asserts that a notification or external transaction has been delivered. Integration effects require explicit durable invocation, wait/correlation and reconciliation in the next workstreams.

H2 tests provide fast engine/transaction feedback but cannot establish PostgreSQL behavior. The explicit `postgres-it` Maven gate runs the real migrations, workflow commands and non-owner RLS checks in an isolated PostgreSQL 19 container. CI must run it and fail if Docker or required evidence is unavailable.
