# Decision validation register

Date: 18 December 2026. Baseline: Java 21, Spring Boot 4.2.0, Flowable 8.0.0, Modulith 2.2.0, PostgreSQL 19.0. Evidence belongs to the source-controlled tests and the exact build reports; no production deployment or capacity measurement is asserted.

## Reproduce

```powershell
./mvnw.cmd clean test
./mvnw.cmd -Ppostgres-it verify
```

Fast tests use an offline test OIDC registration and H2, never the configured external identity service or customer database. The explicit integration profile provisions an isolated real PostgreSQL container and fails if Docker is unavailable. Synthetic local fixtures are reused in the integration gate. Testcontainers' resource reaper cleans up its test database; it does not delete the local Compose database volume.

## Evidence map

| Decision / spike | Executable evidence | Result scope and remaining work |
| --- | --- | --- |
| P0-01 / DEC-01 bootstrap | Maven Wrapper version command, compile/package, `ArchitectureTest` and complete verification command. | Core build/module boundaries pass. Wrapper is Maven 3.10.2; exact resolved Boot/Flowable/Modulith stack builds. Full upstream freshness, SBOM, licenses, integration/AI compatibility remain open gates. |
| P0-03 / DEC-02 model import | `SecureBpmnInspectorTest`: fixture inventory/checksum, XXE, scripts/unsafe hooks, duplicate IDs and size limit. | Initial bounded import allowlist passes. Fixture is repository-authored, not evidence of an actual external Designer export or the entire BPMN/DMN profile. |
| P0-05 / DEC-03 shared transaction | `EngineTransactionTest` with actual Flowable engine/H2; `PostgresExpenseIT` start/completion rollback and outbox/audit assertions. | Engine start/task completion and local writes roll back together on tested configuration. PostgreSQL service tests include the real request/evidence schema. Repeat for dependency/transaction changes. |
| DEC-04 current authority | `AuthorityPolicyTest`; PostgreSQL self-approval, revoked-authority and concurrent-completion cases. | Equality, currency, expiry and limit rules pass. Runtime queries deny self-approval/revoked grant. Concurrent same-command completion creates one effective action. Full concurrent administrative revocation, position/delegation changes and finer lock scalability remain to implement/test. |
| DEC-05 identity / DEC-15 web safety | `WebSecurityTest`: public/private routes, CSRF, forged workspace, field tampering, escaping, validation and decision recovery. Local script polls real Keycloak discovery. | HTTP/template checks pass. Full real login/MFA/global revocation/Keycloak theme/browser/screen-reader and visual review remain required. Browser access host was unavailable during attempted visual inspection. |
| DEC-06 tenant/database isolation | PostgreSQL foreign membership/request denial, non-owner RLS with unset/foreign context, and complete request/approval under supplied runtime grants. | Tested tenant boundaries and runtime privileges pass. Remaining entities, background workers, caches, exports, offboarding and dedicated topology need equivalent tests. Local admin role intentionally bypasses RLS; the separate non-owner test establishes policy enforcement. |
| DEC-07 command contracts | PostgreSQL duplicate-start/hash-conflict, concurrent command, revision-based completion; Java validation and server form field allowlists. | Initial fixed expense contracts pass. Complete versioned OpenAPI/JSON Schemas, mapping AST, import aliases and all generalized module contracts remain to implement. |
| DEC-10 release identity | Local fixture starts exact deployed definition and stores source checksum/schema/form version; database rejects published-content mutation by trigger. | Foundation exists; independent approval, promotion, activation race, partial deployment and migration evidence are not yet complete. |
| DEC-17 evidence | PostgreSQL business rollback and `securityDenialEvidenceSurvivesBusinessRollback`; web denial recorder check; append-only schema triggers and production role guard. | Business and denied-action evidence paths exist; secret-store integration, audit export/access review, comprehensive filter-level denials, rotation and incident/restore exercises remain. |
| P0-06 / DEC-08 durable effects | No worker/provider effect is enabled. | Pending: invocation/attempt/fencing, explicit waits, inbox/correlation, early/duplicate events, unknown-outcome reconciliation and compensation. Pending outbox rows are not delivered notifications. |
| DEC-09 / DEC-11–14 / DEC-16 | Deployment skeleton, selected design and implementation plan only. | Document scanning/storage, HA/session topology, measured recovery/capacity, legal/provider facts, AI and staffing/UAT evidence are not complete. |

## Initial increment verification record

**Initial increment command:** `./mvnw.cmd -B -ntp -Ppostgres-it verify`. Completed at **11:53:47 Africa/Lagos, 18 December 2026**, elapsed 2 minutes 1 second: **BUILD SUCCESS; 19 fast tests plus 11 PostgreSQL tests, zero failures/errors/skips**. The newer run below supersedes the test totals, not these original fixture identities. This is local automated evidence; independent business/security/QA sign-off is still required for a release.

| Input | SHA-256 |
| --- | --- |
| `pom.xml` | `78855BB5D9288782FD6533F3A5E5805738B0CEBB24A8C9A7449BC2FCFF95B3F2` |
| Expense reference BPMN | `670D92C49D43E9E70020BFC7FEFCC8667625E37FC9BB6D476CB53248A0B50D1A` |
| V1 platform migration | `E358AB0EEC38B7FCA5A0689A1C4648535C54745F645D2C9D59D3EAE2091F88BE` |
| V2 expense migration | `C81C2A3574F7E16891180CBF50720760418445E6C6D98C5DCF0BFA064D30C9A9` |
| V3 security migration | `6F3984AE640CDB0C742BA05C061C2874404DD7E20B1751E91BAC35E7AF5C16E6` |

Live local HTTP checks: landing 200 with expected heading, authorization redirect 302 with PKCE S256 and local return port 19090, Keycloak sign-in form 200. No password was submitted in these checks. Full interactive browser and visual inspection could not run because the browser access host was unavailable.

Actual local runtime: Windows 11, Oracle JDK 21.0.2, Maven Wrapper 3.10.2 and Docker engine 28.2.2 running Linux PostgreSQL 19 containers. This is functional correctness evidence at test scale, not a capacity benchmark or a security-patched production runtime qualification.

## Previous verification: configurable runtime increment

Command: `./mvnw.cmd -B -ntp -Ppostgres-it verify`. Completed **12:53:48 Africa/Lagos, 18 December 2026**, elapsed **2 minutes 27 seconds**: **BUILD SUCCESS; 33 fast tests and 24 PostgreSQL integration tests; zero failures, errors or skips**. Evidence: `target/surefire-reports/TEST-*.xml` and `target/failsafe-reports/TEST-com.justjava.justbaf.PostgresExpenseIT.xml`.

| New evidence | Required behavior and observed result |
| --- | --- |
| ObjectRulesTest (5 cases) | Exact high-precision decimals, required/range/date/boolean rules, system/duplicate fields and read-only/unknown writes pass. |
| ModelPreparationTest (4 cases) | Deterministic approved hooks; missing bindings, unknown boolean routes, unsupported capabilities and synchronous loops fail closed. |
| ConfigurationWebTest (5 cases) | Studio/editors and all scalar runtime controls render; business text escapes; public service APIs omit manifests; strict JSON/CSRF and configuration read gates pass. |
| Generic workflow happy path/replay | An independently approved package starts its exact definition; generic listener assigns an eligible reviewer; completion, history and one local notification enqueue persist; replay returns the same result. |
| Sandbox isolation | Failed scenarios cannot retain deployments/instances/effects or advance the package to TESTED. All task actions and ends require passing cases. |
| Explicit end semantics | Swapping end outcomes causes scenario failure even though task actions remain APPROVE/REJECT; the last action cannot masquerade as end outcome. |
| Field/resource isolation | Hidden purpose is absent from the reviewer's object view; read-only patch and foreign-tenant instance access fail without completion. |
| Revision/live authority | Stale object revision and revoked grant leave the task pending. |
| Approval/content immutability | Maker self-review is denied even after granting review permission; edits invalidate reports/checksums; immutable form and published-manifest mutation is blocked. |
| Publication and completion atomicity | Injected failure after deployment/activation restores the prior active pointer and deployment count. Failure after completion restores task/object/evidence and does not retain notification enqueue. |
| Version activation/pinning | New starts select v2, existing v1 instances stay pinned; switching activation back to v1 does not migrate running work. |
| Second tenant reuse | The same model/configuration structure is registered/tested/reviewed/published for Beacon using Bruno/Fatima; Fatima acts and Atlas identities cannot read the instance. No core code changes are required per tenant. |
| Non-owner runtime grants | Both the original and generic workflow complete under `baf_runtime` while unscoped and foreign RLS reads are denied. |

Input identities for this run:

| Input | SHA-256 |
| --- | --- |
| V4 configurable migration | `D6B5367DF57151BC8D0A90828D44B6342165D872FDFE04C6C6E279D1EEBFFAF9` |
| Managed expense original BPMN | `B7C75947BE248ABFC39DDEF9D657B568B0444C8EA83539635A25B9BAA729FFC1` |

Phase 0 is still open for actual Designer exports/licensing, the full threat model/SBOM/license inventory and explicit async wait/early-result proof. The managed executable profile is the bounded acyclic scalar profile documented in ADR-002; wider constructs, workers/providers, positions/delegation, full lifecycle and visual/manual accessibility/UAT remain unverified or unimplemented. These automated results do not waive any of those gates.

Local startup verification at 13:00 Africa/Lagos on 18 December 2026: the updated application started on port 19090 against the existing local database. HTTP checks returned landing 200, configuration and services 302 for anonymous requests, and the schema designer JavaScript 200. Interactive sign-in and visual inspection remain unverified.

## Previous verification: direct authority administration increment

Command: `./mvnw.cmd -B -ntp -Ppostgres-it verify`. Completed **13:24:10 Africa/Lagos, 18 December 2026**, elapsed **3 minutes 9 seconds**: **BUILD SUCCESS; 39 fast tests and 31 PostgreSQL integration tests; zero failures, errors or skips**. Total: **70 tests**. Reports: `target/surefire-reports/TEST-*.xml` and `target/failsafe-reports/TEST-com.justjava.justbaf.PostgresExpenseIT.xml`.

The seven additional PostgreSQL cases establish:

- Scoped, permission-protected grant/revocation with exact decimal limits, persisted reasons, attributable audit, stale-revision rejection and cross-tenant denial.
- Self-grant, foreign member, invalid amount/currency, missing reason and invalid validity interval rejection.
- Independent overlapping grants for one holder without false assignment ambiguity; revoking one leaves the other effective.
- Whole-transaction rollback of grant and audit when an injected failure occurs after the command.
- Future-effective, insufficient and wrong-currency grants cannot assign work; same-tenant foreign-organization recipients are rejected.
- An uncommitted revocation holds the guard: competing task completion waits and is denied after revocation commits, leaving the task pending.
- Direct SQL grant, membership, module permission and tenant-status updates all wait behind a held authority guard. This is serialization evidence, not proof that arbitrary administrative SQL lock order cannot deadlock.

The existing non-owner RLS case now also creates/revokes authority using the deployed runtime grants. Existing fixed and configurable workflow tests pass against the shared AuthorityService. The legacy revocation fixtures are now restricted to `expense.approve` so their cleanup does not mutate unrelated future-dated test grants.

`AuthorityWebTest` adds six fast cases: escaped register rendering and CSRF/revision controls, strict JSON and CSRF rejection, exact decimal/UTC parsing, required revocation revision, denied register access and recoverable form errors with retained input.

V5 migration SHA-256: `9752A589B89015AF05CAD8BD01389826EC9092C9C96858B7C80BB32C2967BB50`. V1–V4 remain unchanged. The local existing database upgraded to V5, and the application started at 13:23:48 Africa/Lagos. HTTP results: `/` 200; `/admin/authority` 302 anonymously; `/api/v1/authority/grants` 302 anonymously; `/css/configuration.css` 200. No authenticated browser management or visual/manual accessibility acceptance is asserted.

Phase 0/full R1 gates remain open. Direct authority administration is a bounded baseline; positions/delegation, membership/permission administration, reassignment/exceptions, idempotent grant creation and wider production/security/UAT qualification remain required. Earlier evidence and its limits remain applicable.

## Previous verification: scoped business audit explorer

Command: `./mvnw.cmd -B -ntp -Ppostgres-it verify`. Completed **13:35:54 Africa/Lagos, 18 December 2026**, elapsed **3 minutes 3 seconds**: **BUILD SUCCESS; 45 fast tests and 35 PostgreSQL integration tests; zero failures, errors or skips (80 total)**. Reports remain in `target/surefire-reports` and `target/failsafe-reports`.

Four new PostgreSQL cases prove bounded timestamp/UUID pagination when timestamps are identical and a newer event arrives between pages; exact action/resource/actor/correlation filtering and inclusive/exclusive date bounds; denied/revoked audit permission and malformed cursor handling; and tenant/organization isolation with update/delete rejection on the existing immutable evidence table. A resource containing SQL syntax remains an exact bound value and returns no unrelated events. The non-owner runtime case now also reads its scoped authority audit event using the deployed grants.

Six `AuditWebTest` cases cover escaped metadata and retained pagination filters, empty results, typed session-scoped API filters, invalid dates/UUIDs/page limits, denied explorer/API access and recoverable browser filter errors. No full authenticated browser, visual/manual accessibility assessment, snapshot export or production-scale performance claim follows from these tests.

V6 audit-index migration SHA-256: `0E4837CD95DD2170DC109A51FD50FDDE94B9FC2EE004E30678A13B39EEDD3C17`. Earlier migrations remain unchanged. Phase 0 and full R1 production/story acceptance remain open as detailed in the implementation plan.

Local verification: V6 applied to the existing database and the updated application started on port 19090 at 13:37:39 Africa/Lagos. HTTP checks returned `/` 200, `/admin/audit` 302 anonymously, `/api/v1/audit/events` 302 anonymously and `/css/configuration.css` 200. These checks establish startup and the anonymous boundary, not an authenticated browser audit journey.

## Latest verification: UI/UX remediation

Command: `./mvnw.cmd -B -ntp -Ppostgres-it verify`. **BUILD SUCCESS at 16:57:00 Africa/Lagos, 18 December 2026**, elapsed **3 minutes 16 seconds**. **55 fast + 40 PostgreSQL integration tests = 95; zero failures/errors/skips**. Reports remain in `target/surefire-reports` and `target/failsafe-reports`.

New evidence covers displayed-versus-active package conflict before any start writes, original pinned replay after activation, 26-request summary/assigned paging and tenant isolation, transactional creation receipts (identical/different payload, rollback, concurrency and permission revocation), enriched searchable authority records and scoped audit directory choices. Web cases cover complete inspection/review/version screens, safe HTML versus API JSON denial, form/scenario input retention, COMPLETE-only suggestions, authorized completed fields, paged references, stale decision comments and safe sign-in/workspace destination handling. An initial expanded pass exposed a recovery view without shared status labels and a test identity missing its issuer; both were corrected before this successful gate.

`scripts/verify-frontend-contracts.mjs` passed six syntax and four executable scenario-contract checks through the available Node runtime. It verifies exact decimal strings, Java DTO field names, existing JSON byte preservation and invalid/numeric patch handling. Its small DOM adapter is not a browser or layout/accessibility assessment. Node is not on the workspace shell PATH; no application dependency was added for these checks.

V7 migration SHA-256: `77077455973447F32013DE69F055EEE6CEF450679EEDAE3CC94E7AA16249C5F1`; V1–V6 remain unchanged. V7 applied to the existing local database; the updated application started at **17:01:49 Africa/Lagos** on port 19090. The browser host was rechecked and remains unavailable. Full visual/authenticated, keyboard/screen-reader/zoom and measured performance sign-off remains outstanding in [the closure register](ui-ux-closure-register.md).
