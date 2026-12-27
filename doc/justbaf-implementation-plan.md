# JustBAF comprehensive implementation plan

**Business Automation Framework Solution — JustJava Business Automation Framework**  
**Prepared:** 18 December 2026  
**Status:** Execution plan revised with the user's technology direction and selected engineering decisions. Spring Boot and dependencies follow the latest stable release policy; Flowable is fixed at **8.0.0**. Decisions in sections 4.1–4.3 are the implementation defaults. Phase 0 verifies them through executable evidence; estimates and production targets remain subject to measurement. This document does not assert that the platform is implemented.

**Execution record:** Five increments now exist: the tenant-aware expense reference, configurable schema/form/package/runtime, guarded direct authority, scoped audit explorer and UI/UX remediation. See [implementation status](implementation-status.md), [decision validation evidence](qa/decision-validation-register.md), [UI/UX closure status](qa/ui-ux-closure-register.md), [implemented API contracts](api/configurable-automation.md) and [developer setup](../README.md). Section 2.3 preserves the pre-implementation review snapshot. The complete 134-story scope and all unfulfilled release gates remain in force.

**Tenant administration workstream (19 December 2026):** The [tenant administration and provisioning implementation plan](tenant-administration-implementation-plan.md) defines the UI, Keycloak integration, first-administrator bootstrap, scoped access, migrations, reliable provisioning, acceptance tests and rollout for this feature. Its access foundation, controlled first-platform-admin bootstrap and local tenant setup/inventory are implemented; IAM provisioning, activation and tenant-admin management remain pending. The 19 December tenant setup regression gate passed 173 tests (110 fast + 63 PostgreSQL integration); actual-realm/browser/operational acceptance remains open. See that plan?s actual implementation status and verification evidence. The existing 134 stories and their outstanding acceptance criteria remain authoritative.

## 0. Implementation progress and aligned next work

This section records implemented behavior as of 18 December 2026. Later sections remain the complete target architecture/backlog; they must not be read as an assertion that every described feature is available. A feature-level implementation does not close a whole story or module when its remaining acceptance criteria are unmet.

### 0.1 Delivered configurable execution path

The framework now registers immutable typed schema/form versions, imports a bounded external BPMN model, binds human/service/end activities, prepares approved hooks, executes synthetic route scenarios, requests independent review, approves an exact checksum, publishes/activates the exact engine definition, renders dynamic forms and records attributable task decisions. The original fixed expense implementation remains a compatibility reference. New configurations use the generic path; they do not require a delegate or Java entity per process.

| Area | Implemented behavior | Remaining scope before its full release gate |
| --- | --- | --- |
| M01/M18 scope and permissions | Live OIDC membership, authorized organization selection, transaction-local PostgreSQL context, scoped configuration/read/write/test/review/publish/initiate permissions, CSRF and denial evidence. | Provisioning/invitations, role administration, quotas/lifecycle/offboarding, global revocation/step-up and production identity qualification. |
| M02 authority baseline | Shared AuthorityService for both execution paths; direct grants with amount/currency/statement-time validity/organization checks; independent minimum-sufficient assignment and completion-time recheck; scoped authority management UI/APIs, reasoned grant/revocation, revision conflicts and atomic audit; database guard participation for grant/membership/permission/tenant-status mutations. | Positions/responsibilities, effective assignments, delegation/acting capacity, membership/permission administration, committee/cross-company rules, reassignment/exceptions, idempotent grant creation and searchable/paginated administration. The shared direct port is not the full planned organization/assignment product. |
| M07 information/forms | Seven scalar types, immutable schema/form versions, visible/editable field lists, required/range/precision/enum/date validation, JSONB objects, participant reads, authorized patches and immutable object revisions. | Relationships, object search/archive UI, schema migration, draft persistence, repeating data, calculated expressions, conditional rules, registered lookups and full form designer/preview. |
| M04 repository/bindings | Bounded UTF-8 XML import, original content/checksum, exact start-form dependency, typed user/service/end bindings, deterministic `managed-v2` preparation, activity inventory and safe profile validation. | Actual Designer export/licensing proof, diagram viewer, partial binding editor, re-import comparison, broader BPMN/DMN profile and versioned capability/mapping AST. |
| M04 test runner | Real Flowable scenarios in a separate rollback-only transaction; required coverage for every task action and end; explicit end outcomes, simulated local capability effects and checksum-bound reports. | Broader process profiles, simulation fixtures/diagnostics, external adapter contract tests and independent process-owner UAT. Synthetic scenarios do not prove authority, provider effects or production capacity. |
| M17 release kernel | VALIDATED → TESTED → REVIEW → APPROVED → PUBLISHED; maker cannot self-approve even with review permission; approval authority rechecked at publication; immutable versions; atomic embedded deployment/activation; prior-version activation. | Environment promotion, deployment operations history, deprecation/retirement, running-instance migration, template upgrade/conflict tooling and operational sign-off. |
| M05/M08 runtime | Exact definition start, trusted context, generic task listener and service/end hooks, participant requests, dynamic forms, live authority, optimistic revisions, idempotent commands, immutable actor/authority evidence, decision timeline and pinned running versions. | Candidate claim/release, modeled return/rework, reassignment/escalation, explicit exception console, cancellation/compensation and complete task lifecycle. |
| M09/M11 local kernel | Approved `notification.enqueue` operation persists an outbox request through the generic delegate; sandbox execution does not dispatch it. | Durable invocation/attempts, worker leases/fencing, inbox/correlation, external effects/reconciliation, channel delivery/receipts and notification management. Queued is not delivered. |
| M18 business audit explorer | Organization/tenant-scoped, live-permission search over immutable business audit events; exact action/resource/actor/correlation and UTC time filters, bounded timestamp/UUID pagination, responsive browser explorer and session API. | Stable exports, retention/legal holds, complete action-capture coverage, incident/denial operations, access monitoring, historical identity labeling and production/security/UAT qualification. This is a live metadata feed, not a consistent export snapshot. |
| X01 interface | Configuration Studio, structured schema editor, immutable form selector, BPMN/binding import, scenario/review/publication screens, published services, dynamic requests and timelines; role-aware navigation and strict session APIs. | Visual BPMN/mapping editors, full responsive/visual/manual accessibility/usability qualification, branded Keycloak flows and remaining enterprise screens. |

### 0.2 Current executable and contract limits

- Managed execution currently accepts one process, one start, at least one end, acyclic user/service/exclusive routing, at most 200 flow nodes and 20 ends. Parallel execution, subprocesses, loops, multi-instance, messages, timers, DMN and external writes remain disabled until their implementations and dedicated tests pass. Secure inspection accepting an element does not imply that the managed executable profile enables it.
- Schema fields support TEXT, LONG_TEXT, DECIMAL, INTEGER, BOOLEAN, DATE and ENUM, up to 50 fields. Forms select fields from an exact schema version; initial object context is the primary object only. Money uses normalized decimals and explicit currency fields. Top-level amount/currency references are typed bindings, not an unrestricted expression/mapping language.
- Human bindings support INITIATOR with COMPLETE, or AUTHORITY_BASED with independent APPROVE/REJECT and current financial scope. Each task owns a distinct boolean routing output. Every end maps explicitly to APPROVED, REJECTED or COMPLETED. `justBafEndListener` records the actual end outcome; the last task action is not authoritative for process outcome.
- The approved generic hooks are `justBafTaskListener`, `justBafActivityDelegate` and `justBafEndListener`. They resolve immutable server-owned context, never client-selected bean names. The sole current service operation is local notification enqueue; arbitrary code/network/AI execution remains prohibited.
- Existing published instances retain exact package/schema/form/binding/model identity after a new version is activated or a previous version is restored for new starts. Publication is a single verified embedded transaction. Separate DEPLOYING/DEPLOYMENT_FAILED operational records and cross-environment promotion remain planned; failed local publication currently rolls back deployment and pointer changes together.
- The implemented source packages are `objects` (M07), `repository` (inspection/preparation in M04), `release` (bundle lifecycle in M04/M17) and `workflow` (M05/M08 and the local capability adapter), using named public APIs. The legacy `expense` module remains alongside them. Physical Maven extraction remains a later repository migration, not a completed deliverable.
- Published-service and participant APIs return scoped summaries/field-filtered records, not raw manifests. Configuration APIs require separate permissions. Current APIs are OIDC-session/CSRF based, use body UUID command keys and expected revisions, and have bounded lists; bearer clients, full OpenAPI/JSON Schemas, standardized header aliases and stable paginated cursors remain deliverables.

### 0.3 Evidence and remaining critical path

The verification command is `./mvnw.cmd -B -ntp -Ppostgres-it verify`. The source-controlled tests cover module boundaries, model/input safety, exact decimal handling, rendered controls/API access, scenario rollback, action/end coverage, independent approval, changed-checksum invalidation, immutable manifests, publication rollback, current authority, hidden/read-only fields, object conflicts, native engine/business rollback and pinned versions. The validation register records the exact latest counts, fixture hashes and limitations. A local test is not a signed production acceptance.

Continue with these R1 dependencies, retaining their original story/AC IDs:

1. Finish actual external Designer export/licensing verification, threat model, complete dependency/SBOM/license inventory and the explicit async wait/early-result proof. These outstanding Phase 0 items still gate dependent capabilities.
2. Extend the implemented direct AuthorityService and scoped grant/revocation administration into tenant/organization administration, positions/responsibilities, effective assignments, delegation and acting capacity. Keep the shared guard protocol for all authorization mutations; add the still-missing provisioning, membership/permission management and reassignment operations.
3. Extend schema/form/binding configuration with drafts, relationships, conditional/calculated data, lookup/mapping contracts and a visual model/form configuration experience. Preserve existing immutable versions while extending the supported profile.
4. Complete the R1 task experience, resource-specific initiation policies, in-app notification delivery, exception operations and remaining audit capture/retention/export acceptance, identity experience and comprehensive story-level AC evidence. Extend the implemented audit explorer rather than introducing another audit store.
5. Complete release promotion/retirement and template installation, scoped restore/load/security/accessibility/UAT readiness. R1 is not complete until all its assigned Must stories pass or have an explicit approved scope revision.
6. Then extend the same verified ports into R2 durable integration/procurement, R3 discovery/governance/analytics and R4 governed AI. The existing 34-week schedule remains an uncommitted staffing scenario and must be re-estimated from remaining work and actual throughput.

Implementation details and rationale are recorded in [ADR-002](adr/ADR-002-configurable-runtime.md). No original requirement has been silently removed or reassigned to a later release by this progress update.

### 0.4 Direct authority administration increment

Both legacy and managed workflow assignment/completion now use the same `security::api` AuthorityService. Only ACTIVE, sufficient, currently effective grants for another active member of the selected organization qualify. Multiple grants for one member do not create a false assignment tie. Revocation and completion serialize through the tenant guard, followed by a fresh membership/permission/authority check. V5 also guards direct database changes to grants, membership, module permissions and tenant status. Administrative scripts must acquire tenant guards before other row locks; arbitrary SQL lock ordering may still require a whole-transaction retry after a deadlock.

The `/admin/authority` register provides labeled responsive grant/revocation forms, a current/revoked record view, reason entry, explicit UTC validity, optimistic revisions, escaped names and CSRF protection. `authority.manage` is distinct from workflow decision and configuration permissions. Managers cannot grant themselves authority. Local Alice/Bruno receive the management permission; production grants require explicit provisioning. APIs and limits are documented in [authority administration contracts](api/authority-administration.md) and decisions in [ADR-003](adr/ADR-003-direct-authority-administration.md).

Revocation retains historical evidence and does not automatically reassign pending tasks or remove another overlapping grant. Each accepted grant creation is a separate record. The broader M01/M02 stories and their remaining acceptance criteria remain open; this increment does not establish position/delegation, committee, invitation/offboarding or production acceptance.

Verification for this increment completed on 18 December 2026 at 13:24:10 Africa/Lagos: `./mvnw.cmd -B -ntp -Ppostgres-it verify` passed **39 fast and 31 PostgreSQL integration tests (70 total)** with no failures/errors/skips. Evidence includes grant/audit rollback, scoped management, overlapping grants, guarded revocation versus completion, direct SQL guard participation and non-owner administration. V5 applied to the existing local database; startup and anonymous HTTP boundaries passed. Visual/manual accessibility and authenticated browser acceptance remain pending. See the validation register for exact evidence and migration identity.

### 0.5 Scoped business audit explorer increment

The `audit` module exposes a named public AuditReader API and reads the existing append-only evidence store. `/admin/audit` and `/api/v1/audit/events` require live `audit.read`, derive scope from the selected membership and always constrain tenant plus organization. Administrators can filter exact action/resource/actor/correlation and a half-open UTC time range. Default pages contain 25 events, with a maximum of 100, ordered by timestamp and UUID. Keyset cursors retain deterministic ordering for identical timestamps without unbounded offsets/count queries. V6 adds supporting indexes and the runtime role receives scoped audit SELECT access.

The UI reuses the shared design system, with labeled filters, escaped evidence, readable event cards, explicit UTC timestamps, a useful empty state, recoverable validation errors and an older-events link retaining filters. Actor directory names are current labels; the recorded member UUID remains authoritative. No business form values, raw model artifacts or security-denial records are returned. Local Alice/Bruno receive audit-read permission; production provisioning remains explicit.

This is a live business metadata feed. It does not provide a repeatable-read export, historical actor-name snapshots, retention/legal holds or incident operations. Late commits can appear behind a cursor, and recorded timestamp/UUID sorting is not causal ordering. Full M18-005 and other story criteria remain open pending capture coverage and the wider governance/production evidence. See [implemented audit contracts](api/audit-explorer.md) and the validation register.

Verification completed on 18 December 2026 at 13:35:54 Africa/Lagos: `./mvnw.cmd -B -ntp -Ppostgres-it verify` passed **45 fast and 35 PostgreSQL integration tests (80 total)** with zero failures/errors/skips. New evidence covers identical-time pagination with newer inserts, exact parameterized filters, half-open dates, live permission revocation, tenant/organization isolation, immutable events, escaped rendering and non-owner audit reads. Visual/manual accessibility, authenticated browser acceptance, stable exports and production capacity remain unverified.

V6 also applied successfully to the existing local database. Updated startup on port 19090 and anonymous audit-page/API sign-in redirects passed at 13:37 Africa/Lagos; the landing and shared stylesheet returned 200. All 134 story rows remain in the plan.

### 0.6 UI/UX review and acceptance corrections

The comprehensive [UI/UX and reliability review](qa/ui-ux-review.md), 18 December 2026, covers the implemented screen/API journeys and records 19 open findings: four P1, thirteen P2 and two P3. The fresh verification gate passed 80 tests at 14:04:04 Africa/Lagos. Automated correctness does not constitute visual or end-to-end usability acceptance; browser access was unavailable and native app selection timed out.

Before broad user/business acceptance, correct light-surface button contrast, bind the version displayed on a start form to submission expectations, expose complete independent-review information and provide safe HTML recovery for conflicts/authorization/session failures. Then unify service/request navigation, improve task identification and historical forms, preserve editor input, surface API-only management operations in the UI, and qualify accessibility, responsive behavior and authenticated performance. The review specifies evidence, source locations and acceptance checks for each item. All findings remain open; no implementation or story gate is closed by this review.

### 0.7 UI/UX remediation and remaining sign-off

Section 0.6 is the original review snapshot. The current [closure register](qa/ui-ux-closure-register.md) supersedes its status statements. Changes address all 19 finding areas, including the four P1 corrections: contrasting light-surface controls, expected-version browser initiation, a complete readable review bundle and safe browser recovery. Regression evidence also covers retained input, completed participant fields, inspectors/previews, draft revision and previous-version activation screens, and safe deep-link continuation after workspace selection.

Requests now have scoped metadata summaries, unique references, UTC times, assignment indicators and paged All/Started by me/Assigned to me views; the UI no longer loads complete object/form/history detail per row. Navigation permission flags share one scoped transaction. Both reference-area destinations remain explicitly accessible. Authority adds effective states, change evidence, search and paging; audit adds scoped directory/action choices and UTC presets. Guided binding/scenario controls complement advanced JSON, and a connected activity overview complements original BPMN and exact dependencies. Neither is a full visual BPMN modeler or accessibility qualification.

V7 introduces immutable forced-RLS browser command receipts. Schema/form/package/example/grant creation commits its result and receipt atomically, rejects changed-payload reuse and rechecks permission on replay. This does not imply that all existing APIs have a universal idempotency-header contract. The [remediation contracts](api/ui-remediation-contracts.md) document compatibility and bounds.

Verification completed **16:57:00 Africa/Lagos, 18 December 2026**: `./mvnw.cmd -B -ntp -Ppostgres-it verify` passed **55 fast + 40 PostgreSQL tests (95 total)** with zero failures/errors/skips. Six frontend syntax and four scenario-contract checks also passed. V7 applied to the existing local database and the application started at 17:01:49 on port 19090.

**Full UI/UX sign-off is not yet granted.** The browser host remains unavailable. Authenticated visual/keyboard/screen-reader/zoom/responsive acceptance, actual Keycloak first-login/logout/expiry journeys, business-owner review and deployment-sized authenticated performance measurements remain required. The closure register distinguishes implementation from acceptance. No original story, production gate or remaining R1–R4 scope is waived.

## 1. Purpose and intended outcome

Build JustBAF as a configurable enterprise automation platform that coordinates people, business records, policies, decisions, documents, existing applications and bounded AI. Its defining acceptance test is that an independent consultant can configure and publish a supported process for a second tenant, with different organizational responsibilities and integration providers, without changing core Java code.

Deliver working vertical slices: **R1 core Expense Approval**, **R2 integrated Procurement**, **R3 discovery, governance and operational intelligence**, and **R4 governed supplier evaluation**. Security, accessible UI, auditability, recoverability and release discipline are part of each slice. They are not final-stage additions.

JustBAF owns configuration, enterprise authorization, business objects where appropriate, workflow coordination and evidence. Flowable owns process and task execution. Keycloak owns credentials. JustHR, JustAccounting, JustTrade and third-party domain systems retain their respective authoritative transactions. Changes beyond supported configuration require an explicit model or capability revision.

## 2. Source review and interpretation

### 2.1 Documents reviewed

| Source | Reference | Material used in this plan |
| --- | --- | --- |
| [Enterprise Architecture v1.0](JustBAF_Enterprise_Architecture_v1.0.docx) | JBAF-ARCH-001, sections 01–27 | Trust boundaries, 18 modules, transaction and isolation invariants, durable execution, deployment, verification and open decisions. |
| [Master Engineering Guide v2.0](JustBAF_Master_Engineering_Guide_v2.0.docx) | JBAF-DEV-001, Parts 01–24 | Engineering contracts, schema conventions, screen catalogue, reference packages, acceptance catalogue, indicative staffing and 34-week scenario. |
| [Master User Stories v1.0](JustBAF_Master_User_Stories_v1.0%281%29.docx) | JBAF-M01–M18 and JBAF-X01–X03 | 134 individually identified stories, each with three acceptance scenarios; story-level release assignments take precedence over epic defaults. |

All three sources describe proposed designs, not validated implementations. The engineering guide explicitly gives Parts 09–24 precedence where they expand or supersede earlier material. The user's subsequent direction fixes Flowable at 8.0.0 and requires latest stable Spring Boot/dependencies; this revised plan resolves the technical choices left open by the sources. Preserve the original documents; record these selected decisions in ADRs and update contracts through controlled review.

The review covers their technical and functional content. This is an implementation synthesis, not a Word formatting audit or an independent vendor compatibility or legal compliance certification. Exact vendor versions and legal obligations are validation tasks rather than assumed facts.

### 2.2 Findings that affect implementation

| Finding | Resolution and implementation consequence |
| --- | --- |
| Engineering filename/title says v2.0, while its document-control table says v1.0. | Treat the supplied v2.0 file and later implementation specifications as the working source; correct metadata through document control without silently changing requirements. |
| Module defaults differ from individual story releases. | Track each story's release. M09-001/005, M11-003, M12-002 and X03-002 are explicitly R1 foundations despite later epic defaults. M02-008/009 and M04-006/008 are R2; M10-006 is R4. |
| The original roadmap places some governance and release work late. | Implement minimum policy enforcement, immutable manifests, independent approval, promotion and rollback in R1. R3 adds advanced policy management, waivers and impact reporting. |
| Release examples use REVIEW/UNDER REVIEW and PUBLISHED/ACTIVE inconsistently. | Implement section 4.3's package/deployment states and separate active pointer; record aliases in ADR-STATE. |
| Invocation examples combine worker status, business outcome and waiting status. | Implement section 4.3's separate invocation outcome, attempt/lease status and correlation schemas. |
| Authority examples use REVIEW and REQUIRES_REVIEW; assignment keys also vary. | Use section 4.3's canonical enums/strategy identifiers and import aliases. REVIEW never permits execution. |
| Mapping namespaces vary between examples. | Use section 4.3's canonical namespaces and bounded typed AST; normalize through a validated importer, never unrestricted expression evaluation. |
| An expense snippet uses `jebafActivityDelegate`; other snippets use `justBafActivityDelegate`. | Use an allowlisted canonical hook and deterministic preparation; reject unknown hooks. Rebuild complete executable BPMN rather than copying illustrative fragments. |
| Table lists and API samples are incomplete and sometimes disagree on response codes. | Produce physical DDL, nullability, indexes, OpenAPI and JSON Schemas before dependent implementation. Use 201 for synchronously created resources and 202 for accepted durable commands; document each endpoint explicitly. |
| M03 discovery is R3 but process design is needed earlier. | Perform analyst-led discovery and maintain approved lightweight records for R1/R2; deliver the full discovery product UI in R3. |
| Restore/capacity stories are R1, while the roadmap also has final hardening. | Require scoped restore, security, workload and operational evidence at R1; broaden to enterprise/AI topology later. A limited demo cannot satisfy a production pilot gate. |
| UI sections contain two close navy/teal token palettes and static sample values. | Use section 12's selected navy/teal tokens, verify contrast and record adjustments in UX-ADR; never publish fabricated product metrics. |

### 2.3 Pre-implementation repository baseline

Inspection found a single Maven Spring Boot application using Java 21. `pom.xml` declares Spring Boot parent `4.1.3`, JPA, Spring Security, OAuth2 client, Thymeleaf, MVC and PostgreSQL dependencies. Source contains the bootstrap class, a Keycloak OIDC security configuration, a dashboard controller, a simple welcome template and a context test.

The security configuration protects all routes except `/error`; therefore the required public landing and static asset routes still need deliberate access rules. The welcome dashboard displays OIDC profile information and is not the required operational workspace. No Flowable integration, domain engines, migrations, package fixtures, architecture checks, deployment stack or complete UX implementation was found in the inspected source tree.

The existing POM's version declaration is not evidence that the full proposed stack compiles together. The implementation target is now Spring Boot 4.2.0 or a newer stable release available at implementation freeze, with Flowable exactly 8.0.0 and latest stable dependencies under section 4.1. Phase 0 must prove the resolved combination, including Security/Thymeleaf extras, Jackson 3, Modulith and Camel. The existing mixed-case Java package `com.justjava.JustBAF` differs from the selected lowercase namespace; migrate early to `com.justjava.justbaf` before module growth. Preserve the existing user modification to `application.yml`; review configuration safely without exposing secrets or overwriting unrelated work. This planning task does not change the POM/application code or claim a successful build.

## 3. Scope, invariants and delivery principles

### 3.1 Non-negotiable invariants

| ID | Required invariant | Primary verification |
| --- | --- | --- |
| INV-001 | Tenant data and execution remain isolated across every entry point. | Cross-tenant API, task, document, job, event, cache, export and projection tests. |
| INV-002 | Every protected operation has server-side resource authorization. | Forged IDs, hidden fields, stale sessions and scoped machine identities. |
| INV-003 | Prohibited self-approval cannot complete. | Requester/approver overlap, delegation and committee fixtures. |
| INV-004 | Current amount, currency, scope and delegation authority govern action. | Boundary amounts, transfer, expiry and concurrent revocation. |
| INV-005 | A logical command cannot produce duplicate effective completion. | Concurrent task actions, duplicate starts/events and provider reconciliation. |
| INV-006 | Material actions have attributable immutable evidence. | Audit completeness, write restrictions, integrity and rollback-path tests. |
| INV-007 | AI execution remains within tool, cost, token and time limits. | Injection, budget exhaustion and tool-denial evaluations. |
| INV-008 | Mandatory independent approvals cannot be bypassed by routing or AI. | Policy enforcement at human and service boundaries. |
| INV-009 | Mandatory external effects require confirmation before business success. | Lost response, unknown outcome and failed compensation scenarios. |
| INV-010 | Published dependencies are immutable and running instances remain pinned. | Package checksum, activation failure, upgrade and old-instance tests. |

### 3.2 Scope boundaries

Implement BPMN/DMN import, a read-only model viewer, typed bindings and configuration editors. Do not build a proprietary BPMN modeller, a separate task state machine, an ERP ledger, tenant-supplied executable Java/scripts, arbitrary Camel routes or unrestricted AI. CMMN, advanced mining, universal connectors and infrastructure decomposition beyond measured needs remain separately gated extensions.

Committee approval and cross-company authority are R2 stories; they require explicit quorum and organizational semantics. Support selected tested BPMN constructs rather than claiming the entire standard. Distinguish tenant isolation from organization-level business scope throughout the data and permission models.

## 4. Target architecture and repository evolution

```mermaid
flowchart TD
    U[Employees, consultants, owners and operators] --> WEB[Thymeleaf and HTMX / controlled REST]
    KC[Keycloak OIDC] --> WEB
    DES[External Flowable Designer] --> IMP[Secure import, inspection and preparation]
    IMP --> CFG[Objects, forms, bindings and immutable releases]
    WEB --> APP[Application services, authority and governance]
    CFG --> APP
    APP --> FLOW[Embedded Flowable BPMN and DMN]
    APP --> DB[(PostgreSQL platform schemas)]
    FLOW --> ENG[(Flowable-owned tables)]
    APP --> OUT[Durable invocation and outbox/inbox]
    OUT --> INT[Scoped integration workers and capability gateway]
    INT --> EXT[Authoritative ERP, HR, DMS and communication providers]
    OUT --> AI[Bounded AI worker and tool gateway]
    APP --> STORE[Private S3-compatible documents and artifacts]
    OUT --> PROJ[Analytics and operational projections]
```

Start with a modular monolith, embedded Flowable 8.0.0 and verified shared local transaction infrastructure. Integration and AI workers run as separate processes from their first release, receiving durable requests through application contracts; this keeps their latest dependency sets and external latency out of the core runtime. Use PostgreSQL-backed durable queues initially and no distributed transactions. A broker requires a later ADR supported by measured delivery requirements.

Evolve the existing project in small compiling steps toward the guide's intended structure:

```text
pom.xml                         parent, dependency and plugin management
justbaf-contracts/               IDs, DTOs, event/schema contracts and ports
justbaf-core/                    M01–M18 modular application/domain code
justbaf-web/                     MVC, REST, Thymeleaf, static assets
justbaf-integration-runtime/     approved Camel/adaptor execution
justbaf-ai-runtime/              isolated Embabel/Spring AI dependencies
justbaf-worker/                  worker composition and lifecycle
justbaf-process-packages/        executable expense/procurement/AI fixtures
justbaf-architecture-tests/      module and dependency verification
justbaf-integration-tests/       real engine/database and cross-boundary tests
justbaf-deployment/              Compose, images, environment manifests
doc/                            source specifications and this plan
doc/{architecture,adr,api,database,ux,qa,operations,consultant}/
```

Physical Maven separation is a proposed migration target, not a prerequisite to the first compatibility spike. Prove module discovery and test wiring before restructuring everything. Each domain module uses `api`, `application`, `domain` and `infrastructure`. Domain code does not depend on web or persistence implementations. Expose public DTOs and service interfaces; keep JPA entities and repositories private. Use Modulith and architecture tests to prevent cross-module repository imports and cycles.

Resolve the M05 execution/M17 release cycle with published-manifest and deployment ports in stable contracts, wired at the composition root. Analytics consumes events rather than mutating runtime. Notifications and analytics do not become dependencies of domain transaction code. Keep shared contracts narrow so they do not become an unowned business-service layer.

### 4.1 Selected version baseline and latest stable dependency policy

**Decision:** Use the newest generally available stable Spring Boot and dependency releases at each controlled implementation/release freeze, with the sole explicitly requested engine exception: **all Flowable engine/starter modules remain exactly 8.0.0**. Exclude milestones, release candidates, previews, snapshots and nightly builds. Latest stable is a selection policy; committed Maven versions, frontend lockfiles and container digests must remain exact and reproducible. Never use Maven `LATEST`, version ranges, floating CDN URLs or container `latest` tags in a released build.

The following release observations were checked against official project sources on **18 December 2026**. They establish a starting inventory, not a claim that the combined application has passed compatibility tests. Recheck authoritative release metadata at implementation freeze; adopt newer stable releases through the same gates.

| Component | Selected starting release / rule | Authoritative evidence |
| --- | --- | --- |
| Spring Boot | **4.2.0**; advance to newer stable releases as available. The repository's 4.1.3 declaration is the inspected starting state, not the final target. | [Spring project catalogue](https://spring.io/projects/) and [Boot dependency catalogue](https://docs.spring.io/spring-boot/appendix/dependency-versions/coordinates.html). |
| Flowable BPMN/DMN and their starters | **8.0.0**, fixed by user direction; align all engine modules and forbid accidental mixed versions. Use only required engines; disable unused auto-deployment/engines. | [Flowable 8.0.0 release](https://github.com/flowable/flowable-engine/releases/tag/flowable-8.0.0): Boot 4, Framework 7 and Jackson 3 baseline. This is not proof of this exact Boot minor combination. |
| Spring Modulith | **2.2.0** BOM, then newest stable. | [Modulith reference](https://docs.spring.io/spring-modulith/reference/appendix.html). |
| Apache Camel | **4.24.0**, then newest stable; align Camel artifacts using its BOM. | [Camel downloads](https://camel.apache.org/download/). |
| Keycloak server | **26.8.3**, then newest stable; image digest pinned, realm/theme upgrade tested. | [Official release](https://www.keycloak.org/2026/12/keycloak-2683-released). |
| PostgreSQL server | **19.0**, then newest stable patch/major at controlled freeze; engine/driver/migration/recovery qualification required before production. | [PostgreSQL 19.0 release notes](https://www.postgresql.org/docs/release/19.0/). |
| HTMX | **4.0.2**, then newest stable; self-host exact asset and test version-specific events, inheritance, swaps and CSRF. | [Official HTMX release](https://github.com/bigskysoftware/htmx/releases/tag/v4.0.2). |
| bpmn-js | **18.33.1**, then newest stable; use viewer distribution only. | [Official release](https://github.com/bpmn-io/bpmn-js/releases/tag/v18.33.1). |
| Spring AI | **2.1.0**, then newest stable in isolated AI runtime; refresh before R4. | [Spring AI GA announcement](https://spring.io/blog/2026/11/20/spring-ai-2-1-0-GA-available-now/). |
| Embabel Agent | **1.5.5** observed stable release; verify newest stable metadata and Spring AI integration before R4. | [Official release](https://github.com/embabel/embabel-agent/releases/tag/v1.5.5). |
| Framework, Security, JSON, persistence, migration, telemetry and tests | Boot 4.2.0 managed inventory observed: Framework **7.1.0**, Security **7.2.0**, Jackson core/databind **3.1.8**, Hibernate ORM **7.4.15.Final**, PostgreSQL JDBC **42.7.14**, Flyway **12.11.0**, Thymeleaf/extras **3.1.7.RELEASE**, Micrometer **1.18.0**, Testcontainers **2.0.5**. These are BOM observations, not independent latest-release assertions. | [Boot managed coordinates](https://docs.spring.io/spring-boot/appendix/dependency-versions/coordinates.html); compare every selected coordinate against upstream stable metadata. |
| Other direct/transitive libraries, build tools and service images | Inventory and resolve newest stable releases at freeze; no unverified version numbers are invented here. Include schema validation, storage SDK, malware scanner, secret client, testing/browser/accessibility tooling and observability services. | Record official release/registry URL, resolved version, checksum/digest, license and verification date in the dependency manifest. |

Retain **Java 21** as the source/runtime baseline from the guides, using the latest security-patched supported JDK 21 distribution and exact image digest. Java language/runtime major is a separate platform decision; latest dependency policy does not require chasing short-lived JDK feature releases. If an intended latest dependency requires a newer Java baseline, document its exact requirement and perform a coherent toolchain/runtime upgrade before using it; do not silently choose an older dependency.

Implement a dependency freshness job covering direct and transitive artifacts, plugins, frontend lockfile and container images. Begin with Boot/Modulith/Camel/AI BOMs as coherent families; compare their resolved inventory to upstream stable releases. A newer upstream release must be evaluated, not silently ignored because a BOM selects an older one. Override a version only as an aligned supported family with the complete test gate; when independently newest artifacts conflict, isolate integration/AI runtimes over versioned contracts or resolve the incompatibility explicitly. Never force incompatible JARs together or silently downgrade Boot or Flowable to make the build green. An unresolved combination blocks that affected integration; any departure from the user's version direction must be clearly recorded and returned for a scope/version decision.

Generate an SBOM and resolved dependency manifest with coordinate, selected version, available stable version, source/date, license, ownership/BOM, compatibility status and security findings. Fail release readiness on unexplained freshness drift, dependency convergence errors, mixed Flowable versions or unresolved blocking security findings. Use scheduled update PRs and repeat the focused engine/schema/security/reference tests; rerun broader checks when the changed dependency affects them. This establishes a maintainable latest-release process rather than an unsafe automatic production upgrade.

**Boot 4 / Flowable 8 migration rules:** Standardize new JSON code on Jackson 3 and test JSONB, API/event serialization and engine variable round-trips. Contain any necessary Jackson 2 compatibility adapter at an explicit boundary; never mix mapper types implicitly. Use Jakarta APIs and current Boot 4 starter conventions. Keep all tests on the current Boot-managed Jupiter platform and supported extensions; do not introduce legacy JUnit 3/4/Vintage tests. Validate actual Thymeleaf/extras compatibility instead of inferring compatibility from an artifact's `springsecurity6` suffix. Reject unsafe executable models even when the engine technically supports them.

### 4.2 Engineering decisions and required validation evidence

These are **selected implementation decisions**, not an unresolved questionnaire. Tests remain necessary because engineering judgment cannot establish runtime atomicity, isolation, vendor guarantees or capacity. Phase 0 verifies the decisions; later release gates qualify the added features.

| Decision | Selected implementation default | Validation and pass condition | Owner / timing |
| --- | --- | --- | --- |
| DEC-01 Stack compatibility and licenses | Latest stable policy in 4.1; Flowable 8.0.0; core modular monolith with separate integration and AI worker processes from their first release. Use narrowly scoped starters, exact BOMs/locks and software/license inventory. | Clean dependency resolution/convergence, compile/boot, database migration, OIDC, forms, real BPMN/DMN, JSON round-trip and reference tests. Actual Designer export and license/client-confidentiality terms recorded. No claim that Boot 4 support alone proves Boot 4.2 compatibility. | Architect; Phase 0, repeated on upgrades. |
| DEC-02 BPMN/DMN profile | Versioned allowlist. R1 start/end, user tasks, approved local service tasks, exclusive/parallel gateways and tested embedded subprocesses. R2 explicit message/timer/boundary-error/call-activity and multi-instance needed by committees; explicit corrective capabilities rather than assumed engine compensation. CMMN remains outside scope. | Positive/negative fixture per allowed construct; recursive import/preparation/execution, unsupported extension rejection and exact-version subprocess tests. DMN hit policy/no-match/equality/type tests. Keep failing constructs disabled, not best-effort accepted. | Flowable lead + QA; Phase 0/R1/R2. |
| DEC-03 Transaction atomicity | Embedded engine and JPA use one PostgreSQL datasource and one Spring transaction boundary configured through supported Flowable integration. No XA or remote I/O inside the transaction. Separate schema ownership does not imply separate transaction resources. | Faults after object/context/evidence/outbox writes and engine start/complete roll back every relevant row and engine transition; repeat under concurrency/restart on Boot latest + engine 8.0.0. Failure blocks atomic commands until configuration or a tested recoverable protocol is implemented. | Architect + QA; Phase 0. |
| DEC-04 Authority concurrency | Maintain a tenant/organization authorization revision/guard row. Every relevant membership/grant/delegation/assignment/SoD change and protected completion acquires the same scoped guard before reading current authority; use guard → task → object lock order. Revocation and completion have a documented transaction commit order. | Concurrent revoke/complete test proves no completion after committed revocation. Keep critical sections short; test deadlock/lock timeout and contention. Revoked actors cannot replay stored results without reauthorization. HR updates use the same revision protocol. | Security + backend; R1. |
| DEC-05 Identity | One Keycloak realm per environment by default; platform versus tenant roles separated; organizations/membership/authority remain in JustBAF. Use issuer+subject identity, confidential web client, authorization code with PKCE S256, exact redirects, MFA for privileged roles and step-up for configured sensitive acts. Separate realm/deployment is an enterprise isolation option. | Brokered/local identity, membership switch/revoke, issuer/audience, PKCE, logout/expiry, CSRF, open redirect and MFA tests. Local membership revocation applies at next action even while IdP session exists; define global logout/backchannel behavior explicitly. | Security; Phase 0/R1. |
| DEC-06 Tenant isolation | Shared PostgreSQL platform schema with tenant composite keys, explicit organization scope and forced RLS on platform tenant tables using non-owner/non-bypass runtime roles. No unsupported custom RLS changes to engine tables: protect them through a single tenant-scoped engine adapter; isolate dedicated clients by deployment/database when required. | Cross-tenant IDs/relationships/queries/tasks/jobs/events/cache/exports, unset context, pooled connection reuse and maintenance-role tests all deny leakage. Runtime role has no DDL/owner bypass and unscoped Flowable APIs are inaccessible. | Security + DB lead; Phase 0/R1. |
| DEC-07 Canonical contracts | Canonical enums/strategy keys/namespaces in 4.3; JSON Schema/OpenAPI and immutable versioned contracts. Original examples are normalized through explicit import aliases. | Schema positive/negative tests, serialization round-trip, backward-compatibility diff and unknown-key rejection. Contract fixture changes require schema/version review. | Backend/API lead; Phase 0/R1. |
| DEC-08 Provider guarantees | An external-write operation must declare idempotency, lookup, timeout, uncertain-outcome and compensation semantics. Stable invocation key is persisted before send. Without safe idempotency/lookup, timeout enters manual reconciliation and automatic replay is prohibited. | Provider stub and sandbox: accepted request/lost response, restart/expired lease, duplicate/late/early callback, reconciliation and compensation failure. Confirm one logical effect or keep uncertainty explicit; fencing alone cannot prevent an external duplicate. | Integration lead; R2 per adapter. |
| DEC-09 Document storage/security | Private S3-compatible API; managed S3 with server-side managed-key encryption for production where residency/contract permits; disposable compatible storage locally. Separate quarantine/clean prefixes or buckets, ClamAV scanning, checksums, versioned metadata and authorized download grants with a default 60-second lifetime. Keep storage provider behind a port. | Malware/oversize/type mismatch, scanner outage, malicious preview, cross-tenant download, expired grant, checksum failure and hold/disposition tests. Provider/residency selection is a deployment input; it cannot waive access, encryption or retention rules. | Backend + security; R2. |
| DEC-10 Release activation/migration | Immutable content-addressed manifest, independent checksum-bound approval, idempotent deploy/verify and atomic active pointer update under package/environment lock. New starts pin that pointer; running instances retain dependencies. Migration disabled until explicit compatibility/dry-run approval. | Crash/partial deploy, duplicate publish and concurrent activation tests; v1 waits while v2 starts; restore prior pointer; reject migration with incompatible active activity/pending effect. | Release lead + QA; R1/R2. |
| DEC-11 Hosting/HA | Containerized core with separate integration/AI workers and PostgreSQL-backed durable queues. Pilot may use a single secured host with off-host backups and explicit non-HA status. Enterprise target: two or more core replicas, JDBC-backed Spring Session, coordinated Flowable jobs, managed HA database and redundant identity/storage. | Session/CSRF/logout across replicas, job acquisition under core crash, worker fencing, database failover and storage/IdP failure drills. Choose hosting region/size from deployment budget/residency inputs; do not claim enterprise SLO on pilot topology. | DevOps; R1 pilot/R2 enterprise qualification. |
| DEC-12 Capacity/recovery | Retain source latency/concurrency/availability/RPO/RTO targets as acceptance objectives for the topology qualified to deliver them. Use PostgreSQL PITR/WAL archiving, encrypted off-host backups and object/identity recovery references. Unknown external effects reconcile before restored writes resume. | R1 measures its agreed pilot workload and full scoped restore; enterprise qualification uses the 2,000-session/100,000-active-instance workload, queue/history mix and failure drills. No missed target is relabeled as passed; record measured p95/p99, errors, throughput, RPO/RTO. | QA + DevOps; every pilot and expanded release. |
| DEC-13 Privacy/retention | Default minimize data, private/encrypted access, tenant-scoped exports, no production data in development, no model-provider dispatch until tenant provider/privacy policy is configured. Business/document retention is mandatory tenant configuration before production; no guessed universal period. Legal hold overrides disposal. | Export/hold/deletion/access and prompt/log redaction tests; compliance owner confirms applicable lawful basis, retention, residency and provider terms. Code enforces configured policy; legal/contract facts remain owner-supplied evidence. | Security/compliance; before production/R4 dispatch. |
| DEC-14 AI safety | Separate worker, approved provider/model allowlist and current stable Embabel/Spring AI; suppliers' documents are untrusted input. Default recommendation-only tools, mandatory human selection, hard per-run ceilings and deterministic schema/evidence verification; tenant policy may tighten but not remove protected controls. | Initial ceilings: 120 seconds, 10 tool calls and 20,000 combined model tokens; monetary ceiling must be configured in provider currency before activation. Test injection, invented supplier/evidence, budget/outage/disable/late-result and end-to-end manual fallback. Provider/model is chosen from approved privacy-qualified options, never silently substituted. | AI + security; R4. |
| DEC-15 UX acceptance | Use shared navy/teal design system in section 12, Thymeleaf/HTMX latest stable and viewer-only bpmn-js. WCAG 2.2 AA; responsive core journeys and accessible configuration alternatives. | Contrast tests and automated checks on every released screen; keyboard/screen-reader and 360/768/1024/1440 px review. At least five representative users per primary journey, at least 90% unassisted completion of agreed tasks, no blocking usability issue; record results and sample limits. | UX + QA/product; R1 onward. |
| DEC-16 Staffing/scope | Retain the staffed 34-week scenario, add explicit UX capacity, use two-week increments and story-specific release assignments. Committee approvals use distinct eligible votes and pinned quorum rules; analytics starts with event-derived metrics, not process mining. | Re-estimate after spikes using sized stories and available named roles; every Must story and three ACs remains traced. Pilot sign-off cannot waive unresolved critical defects. Customer-specific quorum/reporting facts must be configured and tested. | Product owner + technical lead; Phase 0 and each release. |
| DEC-17 Secrets and operator access | External secret manager through a credential port; default AWS Secrets Manager in the managed S3 production topology, with an equivalent managed secret backend through the same port for other hosting environments. Local disposable secrets only. Separate runtime/migration/support roles, write-only secret UI, scoped workload identities, time-bound audited support and reason-required intervention commands. | Rotation without package rewrite, masked errors/exports, least-privilege access, support expiry and audit integrity tests; backup/restore includes authorized secret recovery without plaintext dumps. | Security + DevOps; R1 onward. |

Each decision becomes an ADR marked **selected, verification pending**, followed by verified/failed evidence. Provider contracts, legal facts, available staff and actual measured capacity cannot be fabricated by a developer; supply them as explicit deployment/business inputs. The architecture and enforcement defaults above remain fixed while those inputs are obtained. Critical verification failure blocks dependent work, not unrelated implementation.

Maintain `doc/qa/decision-validation-register.md` during implementation with one record per DEC/P0 case: immutable fixture/artifact checksum, resolved versions, environment/hardware, preconditions, reproducible commands, expected and observed API/database/engine/provider state, evidence location, reviewer, date and pass/fail. Every allowlisted construct and adapter needs positive, negative and recovery evidence appropriate to its behavior. Mandatory correctness/security/recovery scenarios must all pass; a flaky concurrency test is a failure to investigate, not an accepted retry-to-green. Run relevant validations in CI with real Flowable 8.0.0/PostgreSQL and repeat after changes to Boot, engine adapters, transaction configuration, identity, schemas or runtime topology. This register is an implementation deliverable, not an assertion that these tests ran during planning.

### 4.3 Canonical resolution of specification inconsistencies

- **Authority:** `PERMIT`, `DENY`, `REVIEW`; normalize source `REQUIRES_REVIEW` to `REVIEW`. Only `PERMIT` authorizes execution.
- **Assignment strategies:** `INITIATOR`, `SPECIFIC_USER`, `UNIT_HEAD`, `PARENT_UNIT_HEAD`, `DIRECT_SUPERVISOR`, `POSITION_HOLDER`, `UNIT_MEMBERS`, `AUTHORITY_BASED`, `PREVIOUS_PERFORMER`, `DECISION_BASED`, `COMMITTEE`. Import aliases `SUPERVISOR`, `POSITION`, `AUTHORITY` map explicitly to their canonical counterparts. Reject unknown keys.
- **Package lifecycle:** `DRAFT`, `VALIDATED`, `TESTED`, `REVIEW`, `APPROVED`, `PUBLISHED`, `DEPRECATED`, `RETIRED`. `UNDER REVIEW` is an import alias for `REVIEW`. Published means immutable and eligible for approved deployment; environment activation is separate.
- **Environment deployment:** `PENDING`, `DEPLOYING`, `VERIFIED`, `DEPLOYMENT_FAILED`, `RETIRED`. The active-registry pointer names one verified deployment per tenant/package/environment. `ACTIVE` is a derived activation fact, not an interchangeable package state.
- **Invocation:** `QUEUED`, `IN_PROGRESS`, `SUCCEEDED`, `BUSINESS_REJECTED`, `FAILED_FINAL`, `OUTCOME_UNKNOWN`, `RECONCILING`, `CANCEL_REQUESTED`, `CANCELLED`. Attempt records separately track `CLAIMED`, `RUNNING`, `SUCCEEDED`, `FAILED_RETRYABLE`, `FAILED_FINAL`, `LEASE_EXPIRED`, next retry time and fence. Correlation records track `RECEIVED`, `PENDING_SUBSCRIPTION`, `CONSUMED`, `REJECTED`. A cancelled process does not imply a cancelled external effect; retain late results/compensation evidence.
- **Mapping namespaces:** `context`, `object`, `objects`, `variables`, `local`, `taskAction`, `result`, `constants`. `context` exposes only trusted declared values; `object` is the bound object role, `objects` contains authorized named relations. Organization values are typed context/reference lookups. Normalize legacy `process` paths through a versioned importer. Each target has an explicit allowlist.
- **Generic hooks:** `justBafActivityDelegate`, `justBafTaskListener` and `justBafEndListener`. End outcomes are explicitly bound and independently verified. Do not accept the misspelled `jebafActivityDelegate` as executable code; report it and prepare a corrected approved artifact with a recorded transformation.
- **Persistence/API/UI:** Platform tables use `baf_` plus module/domain names; Flowable retains engine-owned `ACT_*` naming. Final physical DDL is the enforced contract. Synchronous creation returns documented `201`; a durably accepted asynchronous command returns `202`; task completion returns `200` only after commit. Use the section 12 navy/teal token set as the chosen palette, adjusting color pairs only to satisfy contrast and recording the token revision.

## 5. Phase 0: prove the engineering baseline

**Indicative duration:** weeks 1–2; extend when critical findings require it. **Accountable:** technical lead, with Flowable/integration, security, QA, frontend and DevOps participation.

| Spike/work item | Required result and evidence | Blocks |
| --- | --- | --- |
| P0-01 Repository and build | Reproducible Maven Wrapper build on clean environment; dependency tree, package migration approach and source-controlled test results. | All implementation. |
| P0-02 Compatibility and licensing | Verify the latest stable stack from section 4.1 with Flowable exactly 8.0.0, resolved direct/transitive inventory, Jackson 3, licenses and image digests. Validate Designer use/client confidentiality and DEC-01 evidence. Resolve conflicts through supported family upgrades or runtime isolation; no silent downgrade. | Verified stack integration. |
| P0-03 Actual Designer export | Real exported BPMN/DMN with supported profile, recursive inventory, secure parsing and diagram rendering. Include missing diagram-layout fallback. | Repository/bindings. |
| P0-04 Generic hooks | One approved generic service delegate and task listener resolve tenant, package, scoped activity and typed binding; deterministic prepared-artifact diff. | Runtime. |
| P0-05 Transaction enlistment | Force failures after object update, evidence insert and engine completion; prove all intended local writes roll back together. Repeat start command. | Atomic start/completion. |
| P0-06 Durable dispatch/correlation | Explicit message wait, outbox commit, worker result, early callback, duplicate callback and crash recovery. Verify exact execution correlation. | External writes. |
| P0-07 Isolation | Two tenants, scoped engine adapter, composite keys, RLS prototype with non-owner role, transaction-local connection context and pool reuse tests. | Shared-tenant deployment. |
| P0-08 Object/form prototype | Validated JSONB object, decimal calculation, authorized patch, versioned form, stale conflict and protected-field rejection. | Configurable records/forms. |
| P0-09 Identity/UX prototype | Keycloak login/MFA/recovery theme, trusted membership context, accessible task prototype, CSRF-protected HTMX and safe session expiry. | Experience foundation. |
| P0-10 Threat and operations model | Trust-boundary threat model, local Compose health checks, synthetic seed, observable errors and initial backup/restore approach. | Environment readiness. |

Each spike records owner, hypothesis, source requirement, versions, fixture, exact reproducible commands, expected/observed results, logs and ADR decision. A failed critical spike blocks dependent delivery. If embedded transaction enlistment cannot be proven, design and test a recoverable command protocol before claiming atomic task completion; do not hide the gap behind retries.

Phase 0 implements and verifies the selected state machines, identifiers, BPMN/DMN matrix and authority serialization in sections 4.2–4.3, then produces the initial physical ERD, API/event skeletons and revised estimates. Use the selected realm/session/storage/scanner/secret-access/topology defaults; record exact deployment provider, region, credentials and capacity inputs without reopening settled architecture decisions. Missing evidence is tracked against a named decision and dependent release gate.

## 6. Work breakdown for all product modules

For each work package, implement migrations and constraints, domain rules, application contracts, authorization, events/audit, API and HTMX adapters, UX states, automated tests and operational documentation. Accountable module ownership is assigned during refinement; the role below identifies the discipline that should lead.

| Module and release | Implementation work | Public contracts and acceptance evidence | Lead discipline |
| --- | --- | --- | --- |
| M01 Tenant, R1 | Provision/invite idempotently; settings/branding/features; membership; authorized organization switch; lifecycle; quotas; export/offboarding and holds. | `TenantService`; isolated tenant seed, revoked membership blocked, suspended user commands denied, outstanding effects reconciled and offboarding obligations listed. | Backend + security |
| M02 Organization/authority, R1 then R2 | Units/types/positions; typed reporting edges; effective holders; responsibility codes; grants; acting/delegation; reassignment; HR sync and external IDs. R2 quorum voting and explicit subsidiary grants. | `OrganizationService`, `AssignmentService`, `AuthorityService`; vacancy/cycle/overlap checks, amount/currency boundaries, self-approval denial and concurrent revocation tests. | Backend + analyst |
| M03 Discovery, R3 | Capability/process inventory; owner/trigger/inputs/outputs; evidence; versioned readiness weights; AS-IS/TO-BE approval; requirement-to-package trace. | `DiscoveryService`; reproducible scoring, mandatory-control gaps block approval, exact model/release linkage. Lightweight discovery records precede R1/R2. | Analyst + frontend |
| M04 Repository/bindings, R1 then R2 | Secure import/inventory; original/prepared bytes and hashes; read-only diagram/list; typed start/user/service binding; validation/preparation/scenario sandbox. R2 decision/event/subprocess bindings and re-import reconciliation. | `ProcessRepository`, `BindingService`; missing/unsafe/incompatible binding blocks publication; deterministic preparation; stable scoped ID diff; sandbox cannot call live side effects. | Flowable + backend |
| M05 Execution, R1 then R2 | Exact definition start; context; local delegate; status/history; restart and suspend/resume. R2 durable external wait, exception console, cancel/compensate and approved instance migration. | `ProcessRuntimeService`; rollback proof, single logical start, pinned version, early event retained, late result policy and migration dry-run. | Flowable |
| M06 Decisions, R2 | Secure DMN import/versioning; supported hit policies; typed mappings; threshold and no-match tests; pinned evaluation; minimized evidence. | `DecisionService`; equality boundaries and invalid/missing input cases; routing never grants authority. | Flowable + analyst |
| M07 Objects/forms, R1 | Object type/schema/version; independent records, related objects, revisions, authorized search/archive; schema migration; form designer/renderer/drafts, conditions/calculations/repeating rows and bounded lookups. | `ObjectService`, `FormService`; immutable versions, server-computed money, hidden-field rejection, concurrent patch conflict and old-schema compatibility. | Backend + frontend |
| M08 Human tasks, R1 | Scoped inbox/candidate tasks; atomic claim/release; exact form; completion; return/reject/reassign; history and acting capacity. | `HumanTaskService`; current eligibility and authority, one effective completion, immutable return history and no task state duplication. | Backend + frontend |
| M09 Capabilities/integration, R1 kernel; R2 full | R1 versioned contract registry and controlled local gateway. R2 tenant implementations, mapping designer, approved Camel operations, external IDs, outbox/inbox, callbacks, reconciliation, retries/dead letters and compensation. | `CapabilityGateway`; schemas and side-effect class required, stable occurrence identity, provider success/lost response reconciled, SSRF protection and two-adapter reuse. | Integration |
| M10 Documents, R2; extraction R4 | Quarantine/scan/promote, MIME/size/hash, versions/classification, object linkage, safe generation, authorized access and hold/disposition. R4 provenance-aware extraction/retrieval. | `DocumentService`; unavailable scanner keeps bytes private; historic link pins original version; expired URL rejected and permission changes affect retrieval. | Backend + security |
| M11 Notifications, R1 delivery; R2 full | Durable minimal in-app/email delivery in R1. Add versioned templates, recipients/preferences/consent, channel providers, delivery receipts, monitor/fallback and authenticated inbound responses. | `NotificationService`; logical deduplication, submitted versus delivered, late receipt correlation, sensitive action redirects to authenticated workspace. | Integration + frontend |
| M12 Governance, R1 enforcement; R3 management | R1 enforcement at start/task/API/capability boundaries. R3 policy authoring/versioning/effective dates, bounded independent waivers, evidence reports and active-process impact analysis. | `PolicyService`; deny precedence, REVIEW blocks action, non-waivable controls remain active and denial evidence survives business rollback. | Security + backend |
| M13 Intelligent automation, R4 | Agent/model/prompt registry, routing/privacy, durable execution, permission-aware retrieval, controlled tools, budgets, output verification, human review, evaluations and disable/fallback. | `AgentGateway`; prohibited tool denied outside prompt, fabricated evidence rejected, budget enforced and manual path works during provider outage. | AI + security |
| M14 Analytics, R3 | Versioned metrics; durable event projections/checkpoints; reconciliation/rebuild; scoped dashboard/drill-down/export; baseline comparison and freshness. | `AnalyticsService`; duplicate/out-of-order events do not inflate metrics, rebuilt totals match source and missing baseline/empty periods are explicit. | Backend/data + frontend |
| M15 Templates, R2 | Package dependencies/checksums; confidentiality/license scan; installation mapping wizard; provenance-preserving extensions; three-way upgrade/conflict resolution. | `TemplateService`; two-tenant install without core changes; missing mappings block activation; running instances remain pinned. | Backend + consultant |
| M16 Calendar/SLA, R2 | Versioned timezone/hours/holidays, business-time calculation, task/process/milestone triggers, approved pause/resume, reminders/escalation. | `CalendarService`; weekend/holiday/DST tests, pause idempotency, no obsolete escalation after completion and timer never confers authority. | Backend |
| M17 Release, R1 | Exact manifest/dependency closure; tests/review/maker-checker; environment promotion; deployment reconciliation; atomic activation; retire and rollback. R2 richer upgrade/migration tooling. | `ReleaseService`; changed checksum invalidates approval, partial deployment unavailable, retries find existing artifacts and old runtime dependencies retained. | Backend + DevOps |
| M18 Security/audit, R1 onward | OIDC mapping; scoped RBAC/ABAC/field permissions; machine clients; revocation; secret lifecycle; append-only evidence; privileged support and incident containment. | `SecurityService`, `AuditService`; IDOR/tenant/revocation/secret-redaction tests, restricted evidence readers and incident recovery preserves obligations. | Security + backend |

## 7. Data architecture and migration plan

### 7.1 Physical design deliverables

Produce `JBAF-DB-001`: logical and physical ERDs, ownership, full column dictionary/nullability/defaults, cardinality, tenant/organization constraints, RLS policy, indexes, retention, encryption/classification and migration sequence. Reconcile illustrative `baf_*` and other table names into a single naming convention before migrations.

| Table family | Required records and integrity |
| --- | --- |
| Tenant/identity | Tenant lifecycle, membership/invitation, entitlements/quotas, preferences and identity issuer/subject mapping. Model a global identity with tenant memberships or a tenant-person link explicitly. |
| Organization/authority | Legal entities, unit types/units, positions, reporting edges, effective assignments/responsibilities, grants, delegation, votes and external-ID mappings. |
| Objects/forms | Object type/schema/version; instance/revision/relation; lifecycle/draft; form definition/version; calculations and lookup contracts. |
| Models/bindings | Process definition/version, artifacts/checksums, recursive scoped activities, bindings/revisions, dependency graph, validation and scenario results. |
| Release/runtime | Manifest, approval, deployment/activation registry, process context, object-role references, task-action evidence and command idempotency. Flowable runtime remains engine-owned. |
| Integration/events | Capability/version/implementation, operation/secret reference, invocation/attempt/result, lease/fence, outbox/inbox, subscription/correlation, dead letter and compensation. |
| Supporting engines | Document/version/scan/hold, template/generation, notification/receipt, calendar/SLA/deadline, policy/waiver, discovery/assessment, metrics/checkpoints and agent/evaluation records. |
| Evidence/operations | Append-only audit/process events, intervention, export and incident evidence, with retention/integrity controls. |

Use UUID keys, tenant-scoped natural-key uniqueness and composite `(tenant_id, id)` foreign keys for tenant-owned relationships. Organization consistency needs explicit constraints and application checks in addition to tenant checks. Use UTC `TIMESTAMPTZ` for instants and named business timezones for deadlines; effective dates have documented inclusive/exclusive boundaries. Use `BigDecimal`, explicit currency, precision/rounding rules and a reviewed `NUMERIC` representation; never binary floating-point money.

JSONB contains validated flexible attributes and typed configuration, not a substitute for relational identity, revision, status, tenant or foreign keys. Preserve object/schema/form versions, authorized patches and historical evidence. Tenant/user input cannot select arbitrary field paths or calculate protected values. Add tenant-first indexes for status, references and foreign keys, stable task pagination, pending outbox/invocation partial indexes and measured JSONB indexes. Validate query plans with representative retained history.

### 7.2 Isolation and migrations

Resolve tenant from authenticated, active membership and an authorized organization selection. Propagate tenant, organization, actor/service identity, correlation and causation into jobs, callbacks and events; clear execution context after each unit of work. Include scope in cache keys and storage paths. A browser header or Flowable tenant filter alone is insufficient.

Apply PostgreSQL RLS as defense in depth using transaction-local settings and a non-owner, non-bypass application role. Test connection pool reuse, unset context, system maintenance and workers. Privileged cross-tenant operations need a separate audited path. Decide dedicated database/deployment options for stricter customers without promising they already exist.

Flyway owns platform migrations; disable production Hibernate schema mutation. Coordinate Flowable engine schema upgrades separately using the validated engine procedure. Test empty installation, incremental upgrade, data backfill, old/new binary overlap and failed migration. Use expand/contract for production changes; maintain old fields/dependencies through the compatibility window. Object schema migration is an explicit business-data operation, separate from database DDL. Restore is not a routine application rollback.

## 8. Core command and authority contracts

### 8.1 Initiate process

1. Authenticate and verify active tenant membership, organization and initiation policy.
2. Resolve the active approved release and exact deployed definition ID; reject partial/inactive packages.
3. Validate the start form and object schema, calculate derived fields, validate existing-object links and check quotas.
4. Check idempotency scoped by tenant, actor/client and operation, including a canonical request hash.
5. In the verified local transaction, create/link object and revision, persist trusted process context, start Flowable and append evidence/outbox.
6. Commit and return the documented process reference. A duplicate authorized command returns its prior result; changed payload with the same key returns conflict.

Do not duplicate start-form data entry in an initial user task. Flowable variables contain routing values and object references rather than full records, documents or secrets.

### 8.2 Assign and complete human work

Assignment resolves originating unit/responsibility, effective position holder, valid acting/delegation and eligible independent candidates. Strategies include initiator, specific person, unit/parent head, supervisor, position holder, unit members, authority, previous performer and decision-derived selection. Normalize strategy names in contracts. Zero/ambiguous results create a controlled exception or explicit candidate policy, never silent administrator assignment. Keep listeners local and bounded; synchronize external HR data outside the engine transaction and expose its source/freshness.

Completion must load the tenant-scoped active task and exact binding; lock or version-check task/object; verify current membership, candidate/assignee eligibility, acting position, grant/delegation, organization, amount/currency and prior actors; validate the allowed action and exact form; apply only authorized fields; append immutable action/authority evidence; map allowed routing variables; complete Flowable; write outbox; commit once.

Use DEC-04's scoped authorization guard/revision and deterministic guard → task → object lock order. Authority-changing commands and protected completion participate in the same protocol, so revocation/approval serialize by transaction order. Enforce one effective completion through engine semantics plus database evidence uniqueness. Distinct committee votes are not multiple completions of one ordinary task. Test concurrent claims, approval/rejection races, revocation races, contention and deadlock recovery before relaxing lock granularity.

Pinned process/form/decision contracts coexist with live security revocation and current authority checks. Preserve historical acting capacity after transfers. Return `409` for stale revision, deny revoked authority without mutating the task and record denials through a separate controlled transaction/path that survives rollback. Bound and monitor that audit path; define fail-closed behavior for material actions if mandatory evidence cannot be persisted.

## 9. Secure model repository and binding implementation

Define a supported-profile matrix for BPMN and DMN with import, validation, runtime and test status. Begin with start/end, user/service tasks, exclusive/parallel gateways and verified embedded subprocess behavior. R2 adds tested message/timer/boundary error/call-activity semantics. Inclusive gateways, multi-instance, compensation and event subprocesses require dedicated compatibility evidence; committee work depends on tested multi-instance/vote aggregation. CMMN remains deferred.

The pipeline is upload → bounded secure parse → recursive inventory → immutable original/checksum → typed draft bindings → deterministic preparation → structural/security/dependency validation → scenario tests → independent approval → deploy/verify/activate. Reject XXE/DTD/external resolution, path traversal, oversized XML/archives, decompression bombs, tenant scripts/classes/listeners, arbitrary bean expressions and unsupported executable extensions.

The binding identity includes tenant, package version, exact deployed definition and scoped activity ID. Preserve IDs, parent scope and diagram layout; never bind by display name. Separate original from prepared artifacts and record transformer version. Preparation may add allowlisted hooks; changing routing or wait semantics requires a new explicitly reviewed model version.

Typed start/user/service/decision/message/timer/call/end bindings include exact dependencies, object role, permitted mappings, authority/action contract, execution policy and SLA where applicable. Validate both source and target types, required inputs, protected outputs, routing variables, dependency closure and error/timeout branches. Re-import compares scoped IDs/types/dependencies, carries only compatible drafts forward and quarantines orphan bindings. Published versions remain immutable.

Provide actionable validation codes and activity locations. The scenario runner uses synthetic data and mock capabilities with no production credentials or outbound writes. Static validity is necessary but does not prove correct runtime behavior.

## 10. Capabilities, mapping and durable external effects

### 10.1 Capability SDK

A capability declares key/version, typed input/output schemas, required permission, side-effect classification, execution mode, timeout, safe retry policy, idempotency guarantees, compensation reference and compatibility. The gateway resolves the approved tenant implementation, enforces scope/policy, validates input, dispatches a trusted handler or durable request, validates output and records evidence.

Build a small R1 catalogue for deterministic object/organization/calculation operations and notification enqueue. Extend in R2 with decision, integration, document, policy and event operations; add AI in R4. External applications have explicit identifier mappings, endpoint/auth references and schema contracts. Secret rotation is independent of immutable business contracts.

Mapping uses a bounded typed AST: literal, authorized path, coalesce, decimal conversion, sum/multiply, date addition and external-ID lookup. Define canonical namespaces for context, primary/named objects, routing/local variables, task action and result. Validate null behavior, scale/rounding, collection limits, nesting and authorized write paths at publication and runtime. No arbitrary SpEL, JavaScript, SQL, reflection or tenant-defined URL execution.

### 10.2 Durable protocol

| Step | Implementation and recovery rule |
| --- | --- |
| Prepare | Persist a logical invocation ID unique to process execution, scoped activity and occurrence; loops and parallel/multi-instance branches receive different identities. Retries retain the original ID. |
| Dispatch transaction | Write invocation/outbox and reach an explicit BPMN message wait in one verified local transaction. `flowable:async` alone is not a response wait. |
| Claim | Worker uses bounded claim/lease and fencing token; commit before network I/O. Heartbeat only within authorized bounds. Stale workers cannot overwrite a newer result. |
| Invoke | Send stable provider idempotency/reference; use timeouts, bounded concurrency and approved endpoint/auth configuration. Never keep the core transaction open over a remote call. |
| Persist result | Distinguish confirmed success, business rejection, safe retryable failure, final failure and unknown effect. Save provider reference, minimized evidence and completion event. |
| Receive | Authenticate webhook/source, prevent replay, validate schema/scope and persist inbox before acknowledgement. Deduplicate both event identity and logical invocation result. |
| Correlate | Match tenant, invocation, expected message and exact waiting execution. Retain early events. Resume and mark consumed atomically where proven; stale/duplicate results cannot advance another occurrence. |
| Recover | Reconcile uncertain writes by original provider key/reference. Lease expiry and timeout do not prove failure. Safe retry uses capped exponential backoff/jitter; exhaustion creates an owned exception. |
| Cancel/compensate | Retain outstanding obligations and late results. Compensation is a separately authorized idempotent operation with its own identity; failed compensation stays visible until resolved. |

Implement the separate invocation, attempt and correlation lifecycle schemas selected in section 4.3, including `OUTCOME_UNKNOWN` and `RECONCILING`; validate every allowed transition and late-result race. Do not claim exactly-once external delivery. If a provider lacks idempotency and lookup, document the operational limit, require manual evidence and block automatic replay.

Engineer-approved Camel adapters initially support HTTPS REST/JSON, authenticated webhooks and required OAuth/API-key patterns. Add mTLS/SOAP/SFTP/messaging only against accepted requirements. Defend SSRF through approved hosts/ports/protocols, DNS/IP and redirect validation plus network egress controls. Use scoped machine identities, rate limits, masked diagnostics, contract tests and tenant quotas that do not prevent reconciliation of already-dispatched effects.

## 11. Enterprise supporting engines

**Documents:** Upload into inaccessible quarantine; check actual MIME, extension, size and checksum; scan before promotion. Keep bytes private in object storage and metadata/version/classification/relations in PostgreSQL. Authorize each access before a short-lived download URL. Sandbox previews and template rendering, constrain generated content and deduplicate logical generation. Retention/legal hold applies to metadata and bytes. Scan outage never makes content available. R4 extraction retains provenance and current permission filtering, including any retrieval index.

**Notifications:** Resolve authorized recipients from current context; validate versioned placeholders and channel constraints; enqueue transactionally with logical dedup key. Model queued/submitted/delivered/failed separately and deduplicate receipts. Support in-app/email first and approved WhatsApp/SMS with consent/minimization and safe fallback. External sender identity alone cannot authorize a sensitive decision. Inbound responses enter the same authenticated action flow or redirect to portal/step-up.

**DMN and policy:** Pin exact decision definitions, input/output schemas and hit policy; test thresholds, no-match/multi-match and invalid input. Policy enforcement is independent of routing. Deny by default; explicit deny wins unless the control explicitly supports an independently approved bounded exception. Non-waivable controls cannot be bypassed. Record applicable versions, effective dates and reasons. R3 policy-change impact reports distinguish immutable process configuration from live revocation.

**SLA:** Version working intervals, holidays and named timezone. Persist deadline, calendar/policy version and calculation evidence. Define start/pause/resume/completion semantics and one authoritative owner for each timer. Reminders and escalation are idempotent; completion invalidates obsolete escalation. Escalation must find an eligible actor and never grant authority.

**Discovery and analytics:** Approve process owner, AS-IS/TO-BE, risks and controls before configuration. Full R3 discovery supports reproducible weighted readiness and model/release trace. Capture versioned business events from R1 so later analytics does not depend on missing history. Projections have checkpoints, aggregate revisions, deduplication, lag/freshness, rebuild and reconciliation. Define cycle time, waiting/processing time, SLA denominator/exclusions, rework/exception/automation rates and integration/AI cost. Scope aggregate, drill-down and export consistently; flag incomparable periods and missing baselines.

## 12. Professional UI/UX development workstream

### 12.1 Experience principles and design process

Create a calm, credible enterprise product with clear information hierarchy, consistent interaction patterns and fast access to work. Employees should understand what they can request, what needs their action and why an action failed. Consultants should configure supported behavior through typed guided editors. Operators should see evidence and safe recovery options rather than raw engine internals.

Assign a product designer/UX specialist explicitly; do not assume frontend implementation alone covers research and interaction design. Conduct discovery with employees, approvers, consultants, process owners, compliance, integration engineers and operators. Map initiation-to-completion, configure-to-publish and incident-to-recovery journeys. Deliver information architecture, task flows, low-fidelity wireframes, interactive high-fidelity prototypes, content guidance and annotated screen/component specifications before each slice's implementation.

Use the engineering guide's eleven visual blueprints as references: landing, login, operational overview, repository, activity configuration, form designer, organization/authority, inbox, capability registry, release centre and runtime/exception monitor. Validate visual decisions with real persona tasks and synthetic data. Use progressive disclosure, meaningful headings, concise labels and plain error guidance. Display active tenant/organization persistently; switching context clears stale scoped state and warns about unsaved drafts.

### 12.2 Design system and visual quality

Use the selected navy/teal palette: navy `#15364D`, teal `#087F85`, neutral background `#F3F6FA`, border `#D3DDE5`, primary text `#18364D` and secondary text `#64748B`. Selection is not a contrast certification. Define accessible text/background pairs and hover/focus/disabled states; adjust failing combinations under a recorded token revision. Centralize CSS custom properties so no screen invents colors or spacing.

Use Inter where licensed/self-hosted or a reliable system sans stack; approximately 14–16 px body, 20 px section heading and 28–32 px page title with responsive scaling. Use a 4 px spacing base, consistent 8/12/16/24/32 px steps, 8–12 px radii, restrained shadows, aligned columns and tabular numeric display for financial data. Use a coherent licensed icon set with labels; avoid decorative dashboard clutter. Status always includes text/icon, not color alone.

Create a versioned component catalogue implemented as shared Thymeleaf layouts/fragments: application shell, breadcrumbs, scope switcher, page header/action bar, buttons, fields, money/date/reference inputs, error summary, lookup, repeatable table, file scan/upload, data table/card, bounded filters/pagination, badge, timeline, tabs, dialog, alert/toast, empty/skeleton/error state and audit evidence panel. Include usage, accessibility, keyboard behavior and all state examples. Tenant branding may vary approved assets/tokens without weakening contrast or trust indicators.

Desktop uses an approximately 260 px sidebar and 24–32 px gutters where space permits. Define responsive behavior around content-driven mobile/tablet/desktop breakpoints, testing approximately 360, 768, 1024 and 1440 px widths. Collapse navigation on small screens, stack split panels, keep decisions reachable and use cards or deliberate labeled scroll regions for wide tables. Provide print/export layouts for authorized evidence. Avoid requiring horizontal page scrolling for ordinary forms.

### 12.3 Screen delivery catalogue

| Screen / intended route | Core behavior and UI deliverables | First delivery |
| --- | --- | --- |
| Public landing `/` | Product purpose, supported capabilities, trusted branding, secure sign-in; no fictional customer metrics. Define authenticated redirect behavior. | R1 |
| Keycloak identity pages | Branded SSO/login/MFA/recovery/expired-session flows; application does not collect passwords. | R1 |
| Onboarding `/admin/onboarding` | Tenant, organization, membership and seed setup checklist; resumable validation. Extend to package mappings in R2. | R1/R2 |
| Access/tenant settings `/admin/access` | Membership, scoped grants, revocation, locale/branding, quotas and lifecycle evidence. Platform administration has a separate authorized boundary. | R1 |
| Organization `/admin/organization` | Tree plus accessible list/table; positions, vacancies, effective assignments, authority matrix and delegation diagnostics. | R1; committees R2 |
| Catalogue `/workspace/catalogue` | Authorized published services, search/category, description and initiation prerequisites. | R1 |
| Requests `/workspace/requests` | Scoped list, business references, outcome filters, saved drafts and clear current status. | R1 |
| Transaction `/workspace/requests/{id}` | Record, exact bound form, timeline, evidence and permitted actions. Add documents/invocations as delivered. | R1 onward |
| Inbox `/workspace/tasks` | Assigned/offered/claimed/overdue/completed views, stable pagination, priority/due filters, claim/release and task detail. | R1 |
| Objects `/admin/objects` | Typed schema editor, relationships, validation, version diff and migration warnings. | R1 |
| Forms `/admin/forms` | Ordered fields/sections, keyboard reordering, properties, conditional rules, synthetic preview and mobile preview. | R1 |
| Processes `/admin/processes` | Safe upload/progress, diagram plus inventory, binding completeness, actionable validation and test results. | R1 |
| Activity configuration | Diagram/list selection tied to scoped activity; typed form/assignment/authority/capability controls, dependency versions and draft diagnostics. | R1/R2 |
| Import compare `/admin/processes/{id}/compare` | Stable ID/type/scope diff, compatible carry-forward, orphan review and published-version protection. | R2 |
| Capabilities `/admin/capabilities` | Versioned schemas, side-effect class, approved execution policy and local test fixture. | R1 kernel/R2 full |
| Mapping `/admin/mappings` | Authorized source/target selectors, typed transformations, sample preview, errors and protected-write diagnostics. | R2; minimal R1 binding mapping |
| Integrations `/admin/integrations` | Approved application/operation, secret reference, external IDs and masked connection tests. | R2 |
| Decisions `/admin/decisions` | DMN import/view, typed boundary scenarios, version/evidence. | R2 |
| Releases `/admin/releases` | Dependency/checksum diff, scenario evidence, independent review, environment deployment, activation and safe rollback. | R1 |
| Documents `/workspace/documents` | Authorized library/preview, scan status, versions, classification and holds. | R2 |
| Notifications `/admin/notifications` | Template/recipient preview, masked delivery evidence, provider status and safe resend policy. | R2; R1 basic status |
| Calendar/SLA `/admin/calendars` | Timezone, intervals, holiday editor, deadline simulation and escalation validation. | R2 |
| Templates `/admin/templates` | Browse approved packages, install/mapping checklist, provenance and upgrade conflict review. | R2 |
| Runtime `/ops/instances` | Scoped BPMN progress, actual execution state, tasks, attempts, jobs, correlation and intervention evidence. | R1 basic/R2 full |
| Reconciliation `/ops/reconciliation` | Unknown effect, original key/reference, provider lookup evidence, reconcile/escalate and compensation status. No blind replay button. | R2 |
| Policies `/admin/policies` | Scoped versioned rules, review/effective date, waiver approval, control evidence and impact. | R3; R1 enforcement diagnostics |
| Discovery `/admin/discovery` | Inventory, evidence, versioned scores, AS-IS/TO-BE approval and release trace. | R3 |
| Analytics `/analytics` | Defined metrics, organization/period filters, accessible charts/tables, freshness, drill-down and scoped export. | R3 |
| Audit `/admin/audit` | Permission-filtered evidence search, actor/capacity/policy/correlation and authorized export. | R1 basic/R3 advanced |
| Agents `/admin/agents` | Model/tool registry, budgets, evaluations, activation/disable and privacy constraints. | R4 |
| AI review within transaction | Recommendation, source evidence, verification warnings, reviewer decision/amendment and manual fallback. | R4 |

Routes are proposed contracts to finalize with UX/API specifications; they are not existing application endpoints. Hidden navigation is a convenience; every route and fragment enforces authorization independently.

### 12.4 Interaction, accessibility and safety

Target WCAG 2.2 AA and verify semantic landmarks/headings, labels/instructions, keyboard operation, visible focus, text/non-text contrast, zoom/reflow, reduced motion and screen-reader announcements. Prefer 44 px touch targets where practical; verify applicable target-size requirements. Provide accessible alternatives to diagram selection and drag-and-drop editing. Test representative browser/screen-reader combinations and keyboard-only configuration, not just employee forms.

Every screen defines loading, empty, no results, invalid input, forbidden, missing resource, expired session, stale revision, offline/connection failure, pending durable work and terminal failure states. Server-rendered errors preserve permitted input and focus an error summary linked to fields. HTMX swaps restore logical focus, announce outcomes and include CSRF. Draft saving never implies task completion. Disable accidental repeated clicks but rely on server idempotency for correctness.

Financial/material decisions show business reference, amount/currency, action and acting capacity before confirmation. Require rejection/return reasons where configured. Show success only after commit; accepted asynchronous work shows pending and an execution reference. On conflicts preserve the user's draft for comparison and require reload/revalidation rather than overwriting newer data. Safe return URLs avoid open redirects; expired-session recovery must not expose sensitive cached content.

### 12.5 UX acceptance gates

For each release, conduct moderated sessions with at least five representative users per primary journey for initiation, approval and relevant administration/recovery tasks. Apply DEC-15's targets: at least 90% unassisted completion of agreed priority tested tasks, no critical usability issue, no critical/serious automated accessibility finding on released journeys, and no blocking issue in manual keyboard/screen-reader testing. Record task definitions, sample size and limitations; selected targets are not claims of measured success.

Require approved prototype, component/state coverage, responsive browser verification, accessibility evidence, visual regression for stable components and product-owner design review. Confirm the UI explains authority denial, uncertain financial outcomes and version scope without exposing Java class names, raw stack traces or implementation-only details to business users.

## 13. Release, template and environment governance

Separate platform binary deployment from business-package publication. Implement section 4.3's canonical package lifecycle: DRAFT → VALIDATED → TESTED → REVIEW → APPROVED → PUBLISHED → DEPRECATED → RETIRED. Track environment deployments separately as PENDING → DEPLOYING → VERIFIED/DEPLOYMENT_FAILED → RETIRED where applicable, with an atomic active-registry pointer. Record these selected enums in ADR-STATE; aliases are confined to validated source import.

A manifest pins package key/version, original/prepared model checksums, transformation version, object/form/binding/decision/capability/policy/calendar/template dependencies, compatibility, tenant configuration slots and mandatory scenario evidence. Independent approvals identify exact checksum; any material edit invalidates validation/test/approval. Verify dependency closure and record exact engine definition IDs before activation. Failed/partial deployment remains non-startable and can be retried/reconciled by artifact identity.

Promotion carries the same approved artifacts through test/UAT/production while validating environment mappings and secret references. Rollback changes new starts to a prior approved compatible package; it does not migrate running instances or reverse financial effects. Preserve referenced resources until all running/retained instances permit retirement. Running-instance migration needs activity/state compatibility, pending-effect checks, dry-run, approval and evidence.

Template installation creates an isolated tenant draft with explicit local mappings and provenance. Scan reusable artifacts for client information, secrets and license/IP restrictions. Upgrades compare base, local extension and new version; surface conflicts and rerun tests before approval. Prove two tenants use different organizational positions and accounting adapters with the same core release.

## 14. API, event and integration contracts

Deliver `JBAF-API-001` OpenAPI plus versioned JSON Schemas for objects/forms/bindings/manifests/capabilities/events. Define authentication, authorization, request/response examples, pagination/filter bounds, revision/ETag, idempotency scope/retention, errors and compatibility. Controllers call application services and never repositories or unrestricted Flowable REST endpoints.

Initial command families include tenant/membership/org/grants; object/schema/form/draft; model import/validation/binding/scenarios; process start/status; task claim/release/complete; release assemble/review/deploy/activate; invocation status/reconcile; and scoped document access. Add decisions, calendar, templates, discovery, analytics and agents by release. Distinguish end-user APIs from privileged administrative/worker endpoints and authorize both.

Use `/api/v1`, bounded pagination and Problem Details with stable code/correlation ID. Specify `400` malformed, `401` unauthenticated, `403` denied, non-disclosing `404` where appropriate, `409` revision/idempotency conflict, `422` semantic validation, `429` quota/rate limit and `503` temporary unavailable. Never expose stack traces or foreign-tenant existence. Document start response behavior consistently with synchronous creation versus durable acceptance.

Canonical event envelope includes event ID/type/schema version/source, tenant/organization, correlation/causation, subject/business reference, occurred-at and payload; include aggregate revision where ordering matters. Catalogue ProcessStarted/Completed/Cancelled, TaskCreated/Completed, ObjectUpdated, CapabilityRequested/Completed/Failed, SLABreached, PolicyViolation and AgentCompleted with producer, consumer, dedup key and replay policy. At-least-once delivery has no global ordering guarantee. CI checks schema compatibility; breaking changes need a new version and migration strategy.

## 15. Governed AI implementation

Begin only after R2 durable effects and policy gates are reliable. Pin agent objective, prompt/model/provider policy, allowed tools, input/output schemas, maximum time/tokens/tool calls/cost, retry/fallback and human-review policy using DEC-14's starting limits. Run the latest stable Embabel/Spring AI combination in the separate AI runtime selected in DEC-01, with versioned contracts to the core and independent compatibility qualification.

Send minimal authorized context through a model gateway; enforce provider/privacy restrictions and permission-aware retrieval outside prompts. Untrusted documents/model output remain data. Every tool call crosses the capability gateway using tenant-scoped delegated service identity and independent policy/idempotency checks. No direct database access or arbitrary network tools. Supplier evaluation may read/compare authorized quotations; supplier approval and payment remain protected human/domain operations.

Verify structured output, supplier IDs, source prices, arithmetic, evidence access/provenance and deterministic business constraints. Invalid/low-confidence/unavailable results go to review/manual fallback. Reviewer acceptance/amendment is attributable and revalidated. Versioned evaluations use synthetic or permission-cleared datasets and measure schema validity, evidence accuracy, prohibited actions, task quality, latency and cost. Mandatory safety failures block activation. Agent disable prevents new work and applies a policy to in-flight/late results while preserving manual processing.

## 16. Dependency-driven delivery schedule

The guide's 34 weeks is an indicative staffed scenario, not a commitment. Use two-week iterations with release gates; re-estimate after Phase 0 and after each reference process. Security, UX, QA, observability and documentation run throughout.

| Period | Increment | Principal output and gate |
| --- | --- | --- |
| Weeks 1–2 | Phase 0 | Compatibility, secure export/import, transaction/isolation/async proofs, UX prototype, ADRs and revised backlog. Failed critical spike blocks dependent work. |
| Weeks 3–6 | R1 foundation | Local stack/CI, M01/M18, organization/authority, audit/policy kernel, design system/shell, two isolated tenants and first migrations. |
| Weeks 7–10 | R1 configuration/runtime | Objects/forms/drafts, secure import, generic hooks/bindings, controlled start, inbox and atomic completion; minimum capabilities/notifications/releases. |
| Weeks 11–12 | R1 acceptance | Two-tenant Expense Approval, independent publication, version pinning, denial/conflict/restart, scoped restore/load/accessibility/UAT evidence. R1 gate. |
| Weeks 13–18 | R2 durable enterprise slice | Full SDK/mapping, approved Camel adapters, external IDs, outbox/inbox, explicit waits, retries, unknown-outcome reconciliation, operational recovery UX. |
| Weeks 19–24 | R2 completion and pilot gate | DMN, documents, channels/SLA, committees/cross-company grants, template upgrade, re-import/migration, procurement/compensation, consultant handover and production readiness. |
| Weeks 25–27 | R3 | Full discovery and policy management, waivers/impact, reproducible projections, executive/operational dashboards and exports. R3 gate. |
| Weeks 28–30 | R4 | Agent/model registry, retrieval/tool controls, verification/review, supplier fixture, evaluations and manual fallback. R4 gate. |
| Weeks 31–34 | Expanded readiness | Full-stack security/load/failure/restore, operational exercises, training and expanded pilot. Earlier pilots still require their complete scoped readiness gates. |

Critical dependency chain: compatibility/transactions/isolation → identity and organization authority → objects/forms → import/bindings/immutable release kernel → start/tasks → two-tenant expense → durable capability/reconciliation → procurement/reuse → governed analytics/AI. UI components, threat modeling and test infrastructure start immediately. Analytics event capture begins in R1 even though dashboards ship in R3. Do not postpone all of M09/M11/M12/M17 to their broader epic releases.

### 16.1 Initial iteration backlog

| Iteration | Concrete work to refine into issues | Demonstration |
| --- | --- | --- |
| 0 | P0-01–10; source discrepancies/ADRs; dependency matrix; actual export fixtures; prototype and traceability registry. | Real import → generic task → authorized form → rollback/restart; explicit wait receives one correlated result. |
| 1 | Package/bootstrap migration; Compose/seeds; OIDC membership; tenant/organization scope; audit/outbox foundations; CI/architecture checks; visual shell. | Tenant A/B sign in and cannot access each other's records or fragments. |
| 2 | Organization/positions/effective holders; grants/delegation/SoD; lifecycle/quotas; object schema/revisions; authority UX. | Department head resolution, self-approval denial and revoked grant fail safely. |
| 3 | Form renderer/designer/draft; secure model inventory; typed binding registry; local capability and mapping subset; scenario sandbox. | Consultant configures a synthetic expense process without activity-specific Java. |
| 4 | Start and completion transaction; candidate claim; release manifest/independent review/deploy; catalogue/inbox/transaction. | Employee submits, independent approver acts, evidence and notification persist. |
| 5 | Remaining R1 stories including promotion/rollback/offboarding/recovery; two-tenant scenarios; security, usability/accessibility, restore/capacity/UAT evidence. | R1 acceptance pack; unresolved Must items block release or receive explicit scope decision. |

This is a refinement sequence, not a claim that all listed work fits available capacity. Size each story and dependency after the spikes; split oversized work while retaining its original story and acceptance IDs.

## 17. Staffing, ownership and estimation

Candidate team from the guide: one technical lead/architect, two senior Java engineers, one Flowable/integration engineer, one frontend engineer, one analyst/process engineer, one QA automation engineer and 0.5–1 DevOps/security capacity; add one AI engineer mainly for R4. Add explicit UX/design capacity, approximately 0.5–1 during discovery/design and appropriate ongoing review. Product owner and business/compliance subject-matter reviewers must be available for decisions and UAT. These are staffing assumptions, not confirmed resources.

Product owner owns scope/release acceptance; architect owns boundary/compatibility ADRs; security owns threat controls and access review; QA owns independent traceability/evidence; DevOps owns deployment/restore; analyst and consultant own process semantics/configurability; UX owns design acceptance. Each backlog item has a named implementer and reviewer. Use a skills/availability plan so security and DevOps responsibilities are actually covered.

Estimate stories after acceptance fixtures and dependencies are understood. Include design, migration, negative tests, documentation, review and operational work in estimates. Track actual throughput, blocked time and defects; revise forecasts each release. Maintain contingency for engine compatibility, provider contract uncertainty, migration and security remediation. Define infrastructure/model/communication/storage costs separately and agree budget/tenant quota policy before production; no unsupported currency cost estimate is implied here.

## 18. Quality assurance and acceptance strategy

### 18.1 Test architecture

| Layer | Required coverage |
| --- | --- |
| Unit/domain | Assignment, authority, policy combination, mapping AST, schemas/calculations, money rounding, calendars and lifecycle transitions. |
| Module/architecture | Modulith boundaries, no cycles/private repository access, application contract behavior and event compatibility. |
| Database/engine integration | Real PostgreSQL and Flowable with Testcontainers; migrations/RLS, transaction rollback, exact definition start, concurrency and version pinning. |
| Adapter contract | Provider schemas/auth, external IDs, idempotency, lookup/reconciliation, rate limits, webhook signatures and duplicate receipts. |
| Browser/accessibility | Persona journeys, CSRF, session expiry, drafts/conflicts, responsive layouts, keyboard/screen-reader and stable component visual regression. |
| Fault/recovery | Crash before/after commit/effect/result; expired lease/fencing; early/duplicate/out-of-order events; suspension/cancellation and failed compensation. |
| Security | IDOR/tenant escape, revoked permissions, privilege escalation, XML/archive attacks, upload malware, SSRF, webhook replay, XSS/CSRF, secret exposure and AI injection. |
| Performance/operations | Realistic history/cardinality, pool saturation, worker concurrency, queue age, cluster/session behavior, backup integrity, restore and external-effect reconciliation. |
| UAT | Business owners verify routes/authority/outcomes; consultants prove supported configuration independently; operators execute recovery runbooks. |

Model selected safety properties in TLA+/TLC: single task completion, authority/SoD, stable invocation occurrence, deduplicated correlation, immutable activation and bounded AI. Record assumptions/bounded model limits and link counterexamples/decisions to implementation tests. Model checking does not prove the Java implementation or provider behavior.

### 18.2 Acceptance catalogue and traceability

Import all 134 source stories into the backlog with stable IDs and three independently addressable acceptance IDs, yielding **402 source acceptance scenarios**. Retain source title/release and derive atomic technical requirements/tasks without replacing the original criteria. Link `story → AC → design/ADR → API/schema/migration → implementation/PR → automated/manual test → release evidence`. Engineering guide group-level `Mxx-REQ/DEV/AT` examples supplement this trace; they do not replace the atomic stories.

| Engineering catalogue | Focus and minimum evidence |
| --- | --- |
| AT-001–002 | Cross-tenant object/task access denied; extend to jobs/documents/events/cache/export. |
| AT-003–006 | Valid import; unsafe XML, missing binding and incompatible schema blocked. |
| AT-007–010 | Current holder, expired delegation, self-approval and authority limits. |
| AT-011–013 | One concurrent completion, protected fields and stale revision. |
| AT-014–017 | Input validation, command/event deduplication and early event retention. |
| AT-018–020 | Unknown-outcome reconciliation and worker/core restart recovery. |
| AT-021–023 | Runtime pinning, release immutability and authorized document access. |
| AT-024–026 | Prohibited AI tools, invalid result review and SLA escalation. |
| AT-027–030 | Second-tenant reuse, compensation, partial-deployment block and restore. |

Each executable case specifies preconditions, tenant/person/grant fixtures, commands, expected API/database/engine/external state, cleanup and evidence. Source stories are proposed Must items for their assigned releases unless the product owner explicitly changes scope. A passing demo does not waive untested negative/recovery criteria.

### 18.3 Reference packages

**Expense Approval / R1:** Commit actual BPMN with complete flows/default/error branches, object schema, request/approval forms, bindings, organization seeds, policy, notifications, manifest and tests. Tenant A uses E1/H1/F1; tenant B has different IDs/holders. Illustrative H1 limit NGN 100,000 and F1 NGN 1,000,000 route NGN 25,000 to H1 and NGN 250,000 to F1; above limit follows explicit rejection/exception. These are fixtures, not customer policy. Cover requester-as-head, missing holder, reject reason, return if modeled, stale/hidden-field submit, duplicate/concurrent completion, restart and v1 instance surviving v2 publication.

**Procurement / R2:** Employee requests two laptops at NGN 450,000; server computes NGN 900,000. Department endorsement → durable budget reservation/wait → confirmed budget branch → pinned financial DMN → authorized approval → related quotations → human supplier selection → confirmed PO generation → notification. Include insufficient budget, rejection, missing approver, changed price requiring re-reservation/re-authorization, lost response, early/duplicate callbacks, cancel during wait, late success, exactly one logical release of confirmed reservation and failed compensation remaining open. Run the same package with two tenant adapter implementations.

**Supplier evaluation / R4:** Three synthetic quotations, authorized evidence and configured selection criteria. Validate ranked supplier IDs/prices/evidence, prohibit approval/payment tools, require human review and test malicious instructions, invented supplier, inaccessible evidence, exhausted budgets and model outage. The procurement manual path remains usable with AI disabled.

### 18.4 Release and production gates

R1 passes only when its source stories, two-tenant expense, immutable publication, security/authority/concurrency/restart, scoped restore/capacity and accessible UX evidence pass. R2 adds all assigned stories, procurement/unknown-outcome/compensation, document/SLA/security, package reuse and independent consultant pilot handover. R3 requires reproducible metrics, discovery/policy management and scoped reporting. R4 requires approved provider/privacy controls, evaluation gates, verified review and disable/manual fallback.

Every production pilot additionally requires approved threat model, signed business/QA UAT, measured agreed workload, tested restore, incident/support ownership, training, acceptable open-defect register and no unresolved critical risks. Later-phase hardening cannot excuse an earlier pilot from these gates.

## 19. Non-functional targets and operational readiness

### 19.1 Proposed targets to validate

| Measure | Source hypothesis | Validation approach |
| --- | --- | --- |
| Read/local write p95 | 500 ms / 1 s | Separate operation classes, dataset size and local-only latency. |
| Process start/inbox p95 | 2 s / 2 s | Include authorization, transaction and realistic page/filter cardinality. |
| Dashboard p95 | 3 s | Declare projection freshness and aggregate/drill-down workload. |
| Interactive users/active instances | 2,000 / 100,000 | Specify arrival rate, think time, process mix, history, object sizes and engine jobs. |
| Availability | 99.9% monthly | Define service boundary, maintenance policy and telemetry; validate topology and operating budget. |
| RPO/RTO | 15 min / 4 h | Measure backup age and full isolated restore/reconciliation, including identity and object bytes. |

These are not achieved benchmarks or guaranteed SLAs. Agree pilot-specific workload/thresholds first; prove each release's capacity. Candidate full load exercise: 30-minute ramp, 60-minute steady load and 15-minute recovery, extended for soak/failure risks. Record hardware, configuration, p95/p99, throughput, errors, queue age, database waits and headroom. Separate provider/AI duration from local responsiveness. Test noisy-neighbor quotas and recovery work under saturation.

### 19.2 Deployment and CI/CD

Local Compose includes PostgreSQL, Keycloak, private object storage, scanner/mail/provider stubs as needed, core and workers, with health checks and two-tenant synthetic seeds. Supply `.env.example` without production secrets and documented PowerShell/Maven commands. Keep local/test/dev/UAT/prod separate; never copy production data into lower environments without approved sanitization.

Pipeline: clean build → unit/module/architecture tests → migration/real-engine integration → contract/browser/accessibility checks → secrets/dependency/SBOM/license and container scans → immutable image/artifact → UAT deployment/migration rehearsal → smoke/reference tests → authorized production promotion. Protect branches and require relevant security/runtime ownership review. Version schema/API/package artifacts alongside code. Track binary/image checksum and environment mapping separately from business manifest identity.

Pilot may use Coolify/Contabo behind TLS if the architecture decision approves it, with private services, least-privilege identities and off-node encrypted backups. One VPS is not high availability. Enterprise scaling needs multiple core replicas, tested session strategy, coordinated Flowable job acquisition, independent worker limits, HA PostgreSQL and redundant identity/object storage. Prove session/logout and job ownership behavior before enabling replicas.

### 19.3 Observability, recovery and support

Use structured masked logs, Micrometer/OpenTelemetry traces and metrics for API latency, process/task progress, engine failures, database pools, outbox age, invocation/lease state, unknown effects, notification delivery, SLA and AI budgets. Correlate with safe tenant/process/invocation identifiers without putting high-cardinality IDs in metric labels. Define freshness indicators, alert thresholds from load evidence, named owners and runbook links.

Back up PostgreSQL, Keycloak state, object bytes/artifacts/manifests, environment configuration and protected secret recovery material with consistent recovery references. Test encrypted backup access, checksums, retained dependency references and missing-object detection. Restore into an isolated environment with outbound writes disabled; inspect committed tasks/events/records/documents and reconcile external effects before reopening writes. Retain restore timings and achieved RPO/RTO. Database restore can lose acknowledged state, so it needs incident approval and explicit reconciliation rather than automatic replay.

Runbooks must cover stuck outbox/jobs, expired worker lease, missing approver, uncertain budget effect, failed compensation, document scan outage, identity/database outage, partial publication, projection rebuild, AI disable, secret rotation and security incidents. All interventions use scoped application commands with reason/evidence; operators do not edit Flowable tables or arbitrary process variables. Establish support hours, escalation/on-call ownership, incident severity, communications, defect triage and post-incident review before pilot.

## 20. Security, privacy and risk register

Perform threat modeling across browser/identity, tenant/database, model import, integration/webhook, document, AI and operations boundaries. Use authorization code flow with the validated confidential-client/PKCE configuration, issuer/audience checks, secure cookies, session expiry, CSRF, CSP and step-up where justified. Separate platform administrator, tenant administrator, consultant, process owner, compliance, integration engineer, operator and auditor duties. Tenant administration never automatically grants business approval authority.

Classify data, minimize payloads/prompts/logs, encrypt transport/backups, use a secret store and rotate scoped credentials. Establish retention, legal hold, export, disposal, processor/provider terms and support-access policy with legal/compliance owners, including applicable Nigerian data protection and sector requirements. This plan assigns compliance validation; it does not make a legal determination.

| Risk / decision | Accountable role | Mitigation / release blocker |
| --- | --- | --- |
| Stack/export/license incompatibility | Architect | P0 matrix and real exports; approved alternative before dependent code. |
| Engine/business writes fail to share transaction | Architect + QA | Rollback fault tests; recoverable protocol if necessary before atomicity claims. |
| Tenant/organization escape, pooled context leakage | Security | Composite references, scoped adapters/RLS, hostile job/cache/export tests; critical failure blocks release. |
| Revocation race or delegated excess authority | Security + backend | Defined serialization, lock/version evidence and negative concurrency tests. |
| Duplicate/uncertain financial effect | Integration lead | Stable keys, provider contracts, fencing, reconciliation and no blind retries. |
| Unsafe executable model or outbound endpoint | Security + Flowable/integration | Allowlisted model/mapping/operation profile, parser/SSRF tests and egress policy. |
| Mutable or partially active package | Release owner | Checksums, independent approval, dependency closure and atomic registry activation. |
| Missing documents or inconsistent restore | DevOps | Consistent backup references, isolated restore and external-effect reconciliation. |
| Poor UX/configuration errors | UX + product owner | Guided typed editors, prototypes, state/component coverage and persona usability tests. |
| Provider/AI outage, privacy or cost overrun | Integration/AI + security | Contract/rate budgets, approved providers, manual fallback, disable controls and evaluations. |
| Schedule exceeds staffing/skills | Product owner + lead | Post-spike estimates, explicit UX/security capacity, measured throughput and scoped gates. |
| Retention/client IP/licensing unresolved | Compliance + product owner | Approved schedules/terms and template confidentiality checks before production distribution. |

Create ADRs for DEC-01–17 using the selected decisions in sections 4.1–4.3: canonical contracts, realm/tenancy, supported models, transaction enlistment, authority concurrency, provider effects, storage/scanning, activation, topology and AI/privacy. Record owner, selection, rationale, consequences and pending/passed/failed test evidence. Engineering choices have been made; unverified behavior and unavailable external/legal/business facts remain explicit release inputs. Failed critical validations block affected releases.

## 21. Required engineering and handover artifacts

| Artifact | Delivery timing and contents |
| --- | --- |
| JBAF-ARCH-001 and ADR set | Phase 0 baseline; update source/proposal versus implemented decisions and C4/module/trust boundaries. |
| JBAF-SRS-001–010 | Refine core/tenancy, authority, objects/forms, bindings, runtime/tasks, integration, governance/security, AI, release/templates and analytics into atomic traceable requirements. |
| JBAF-DB-001 | Before each module migration: ERD, complete physical DDL/dictionary, constraints/RLS/indexes and migration/retention plan. |
| JBAF-API-001 | Before dependent API/worker work: OpenAPI, JSON Schemas, event catalogue, idempotency/error/compatibility semantics. |
| JBAF-UI-001 | Before each slice: persona journeys, information architecture, design tokens/components, prototypes, screen states and accessibility evidence. |
| JBAF-MOD-001 | R1: modelling conventions, supported constructs, stable scoped IDs, generic hooks; extend R2 for waits/correlation/compensation. |
| JBAF-CAP-001 | R1 kernel/R2 full: SDK, schemas, mapping AST, side-effect/retry/reconciliation/compensation contracts and sample adapter. |
| Executable reference packages | R1 expense, R2 procurement, R4 supplier; full BPMN/DMN/resources, manifest, synthetic seeds and regression scenarios. |
| JBAF-QA-001 | Phase 0 onward: 134-story/402-AC trace, fixtures, CI gates, security/concurrency/recovery/UX/load reports and signed acceptance. |
| JBAF-OPS-001 | R1 scoped/R2 enterprise: deployment/restore, monitoring, support, incidents, safe intervention and rollback versus recovery. |
| JBAF-IMP-001 | R2: discovery-to-publication consultant guide, tenant mappings, handover/training and second-client implementation exercise. |

Retain these under the established `doc` directory and version executable contracts/packages in their intended repository locations. Documentation describes actual behavior and limitations; do not mark a specification complete because a placeholder file exists.

## 22. Definition of ready, done and final acceptance

A story is ready when its persona/outcome, release/dependencies, three source acceptance scenarios, concrete fixtures, contract/schema changes, authorization/failure semantics, UX states and owner are understood and sized. Critical ADR dependencies must be resolved or have an explicit spike first.

A story is done when implementation and migrations are reviewed; boundaries/security/validation/evidence apply; relevant unit/engine/database/contract/browser/concurrency/recovery checks pass; visual/accessibility acceptance is recorded; APIs/events/runbooks are updated; and the original ACs have evidence. An isolated module or attractive screen without secure working behavior is incomplete.

The product is ready for its agreed production scope when an independent consultant discovers/configures/tests/publishes a supported process, repeats it for a second tenant with different responsibilities/providers without core code changes, and hands it over to trained users/operators. Product owner, QA, security and operations sign off the relevant release, including approved risk exceptions and measured limits. R4 completion additionally requires safe verified AI participation with a working manual route.

## Appendix A. Complete story coverage register

The table below preserves every story's explicit release assignment. Each row includes **AC-01, AC-02 and AC-03** from the source backlog; use the full key, for example `JBAF-M08-004/AC-03`, in the traceability registry. Titles are source titles; their detailed criteria remain in the linked master story document. Module work packages are in section 6, experience in section 12, operations in sections 18–20 and implementation acceptance in sections 18.3/22.

| Story | Source title | Release | Work package |
| --- | --- | --- | --- |
| JBAF-M01-001 | Provision tenant | R1 | M01, section 6 |
| JBAF-M01-002 | Configure tenant | R1 | M01, section 6 |
| JBAF-M01-003 | Manage membership | R1 | M01, section 6 |
| JBAF-M01-004 | Switch organization | R1 | M01, section 6 |
| JBAF-M01-005 | Suspend and restore | R1 | M01, section 6 |
| JBAF-M01-006 | Manage quotas | R1 | M01, section 6 |
| JBAF-M01-007 | Offboard tenant | R1 | M01, section 6 |
| JBAF-M02-001 | Model organization | R1 | M02, section 6 |
| JBAF-M02-002 | Assign position holders | R1 | M02, section 6 |
| JBAF-M02-003 | Resolve task assignee | R1 | M02, section 6 |
| JBAF-M02-004 | Define authority | R1 | M02, section 6 |
| JBAF-M02-005 | Delegate authority | R1 | M02, section 6 |
| JBAF-M02-006 | Enforce segregation | R1 | M02, section 6 |
| JBAF-M02-007 | Handle staff changes | R1 | M02, section 6 |
| JBAF-M02-008 | Committee approval | R2 | M02, section 6 |
| JBAF-M02-009 | Cross-company authority | R2 | M02, section 6 |
| JBAF-M03-001 | Inventory processes | R3 | M03, section 6 |
| JBAF-M03-002 | Capture evidence | R3 | M03, section 6 |
| JBAF-M03-003 | Assess readiness | R3 | M03, section 6 |
| JBAF-M03-004 | Approve AS-IS and TO-BE | R3 | M03, section 6 |
| JBAF-M03-005 | Trace implementation | R3 | M03, section 6 |
| JBAF-M04-001 | Import model | R1 | M04, section 6 |
| JBAF-M04-002 | Inspect model | R1 | M04, section 6 |
| JBAF-M04-003 | Bind start event | R1 | M04, section 6 |
| JBAF-M04-004 | Bind user task | R1 | M04, section 6 |
| JBAF-M04-005 | Bind service task | R1 | M04, section 6 |
| JBAF-M04-006 | Bind decisions and events | R2 | M04, section 6 |
| JBAF-M04-007 | Validate package | R1 | M04, section 6 |
| JBAF-M04-008 | Re-import revised model | R2 | M04, section 6 |
| JBAF-M04-009 | Prepare executable model | R1 | M04, section 6 |
| JBAF-M04-010 | Test model | R1 | M04, section 6 |
| JBAF-M05-001 | Start process | R1 | M05, section 6 |
| JBAF-M05-002 | Track instance | R1 | M05, section 6 |
| JBAF-M05-003 | Execute local activity | R1 | M05, section 6 |
| JBAF-M05-004 | Wait for external result | R2 | M05, section 6 |
| JBAF-M05-005 | Recover execution | R1 | M05, section 6 |
| JBAF-M05-006 | Manage exceptions | R2 | M05, section 6 |
| JBAF-M05-007 | Cancel process | R2 | M05, section 6 |
| JBAF-M05-008 | Suspend and resume | R1 | M05, section 6 |
| JBAF-M05-009 | Migrate instance | R2 | M05, section 6 |
| JBAF-M06-001 | Import DMN | R2 | M06, section 6 |
| JBAF-M06-002 | Test decision | R2 | M06, section 6 |
| JBAF-M06-003 | Bind and evaluate | R2 | M06, section 6 |
| JBAF-M06-004 | Review decision evidence | R2 | M06, section 6 |
| JBAF-M07-001 | Define object schema | R1 | M07, section 6 |
| JBAF-M07-002 | Publish schema version | R1 | M07, section 6 |
| JBAF-M07-003 | Create and relate records | R1 | M07, section 6 |
| JBAF-M07-004 | Update record | R1 | M07, section 6 |
| JBAF-M07-005 | Search and archive objects | R1 | M07, section 6 |
| JBAF-M07-006 | Design form | R1 | M07, section 6 |
| JBAF-M07-007 | Configure dynamic fields | R1 | M07, section 6 |
| JBAF-M07-008 | Configure lookups | R1 | M07, section 6 |
| JBAF-M07-009 | Publish form | R1 | M07, section 6 |
| JBAF-M07-010 | Submit form | R1 | M07, section 6 |
| JBAF-M08-001 | View inbox | R1 | M08, section 6 |
| JBAF-M08-002 | Claim and release | R1 | M08, section 6 |
| JBAF-M08-003 | Open task form | R1 | M08, section 6 |
| JBAF-M08-004 | Complete task | R1 | M08, section 6 |
| JBAF-M08-005 | Return or reject | R1 | M08, section 6 |
| JBAF-M08-006 | Reassign task | R1 | M08, section 6 |
| JBAF-M08-007 | Review history | R1 | M08, section 6 |
| JBAF-M09-001 | Register capability | R1 | M09, section 6 |
| JBAF-M09-002 | Register implementation | R2 | M09, section 6 |
| JBAF-M09-003 | Configure application | R2 | M09, section 6 |
| JBAF-M09-004 | Map data | R2 | M09, section 6 |
| JBAF-M09-005 | Execute capability | R1 | M09, section 6 |
| JBAF-M09-006 | Reconcile unknown outcome | R2 | M09, section 6 |
| JBAF-M09-007 | Handle events | R2 | M09, section 6 |
| JBAF-M09-008 | Manage retries | R2 | M09, section 6 |
| JBAF-M09-009 | Compensate operation | R2 | M09, section 6 |
| JBAF-M10-001 | Upload document | R2 | M10, section 6 |
| JBAF-M10-002 | View and download | R2 | M10, section 6 |
| JBAF-M10-003 | Version and classify | R2 | M10, section 6 |
| JBAF-M10-004 | Generate document | R2 | M10, section 6 |
| JBAF-M10-005 | Retain and dispose | R2 | M10, section 6 |
| JBAF-M10-006 | Extract and retrieve knowledge | R4 | M10, section 6 |
| JBAF-M11-001 | Configure templates | R2 | M11, section 6 |
| JBAF-M11-002 | Resolve recipients | R2 | M11, section 6 |
| JBAF-M11-003 | Deliver notification | R1 | M11, section 6 |
| JBAF-M11-004 | Monitor delivery | R2 | M11, section 6 |
| JBAF-M11-005 | Handle inbound response | R2 | M11, section 6 |
| JBAF-M12-001 | Define policy | R3 | M12, section 6 |
| JBAF-M12-002 | Evaluate policy | R1 | M12, section 6 |
| JBAF-M12-003 | Manage exception | R3 | M12, section 6 |
| JBAF-M12-004 | Track control evidence | R3 | M12, section 6 |
| JBAF-M12-005 | Review governance changes | R3 | M12, section 6 |
| JBAF-M13-001 | Register agent | R4 | M13, section 6 |
| JBAF-M13-002 | Configure model routing | R4 | M13, section 6 |
| JBAF-M13-003 | Execute agent | R4 | M13, section 6 |
| JBAF-M13-004 | Verify output | R4 | M13, section 6 |
| JBAF-M13-005 | Review recommendation | R4 | M13, section 6 |
| JBAF-M13-006 | Evaluate agent quality | R4 | M13, section 6 |
| JBAF-M13-007 | Disable agent | R4 | M13, section 6 |
| JBAF-M14-001 | Define metrics | R3 | M14, section 6 |
| JBAF-M14-002 | Build projections | R3 | M14, section 6 |
| JBAF-M14-003 | View dashboard | R3 | M14, section 6 |
| JBAF-M14-004 | Drill down and export | R3 | M14, section 6 |
| JBAF-M14-005 | Compare improvement | R3 | M14, section 6 |
| JBAF-M15-001 | Package template | R2 | M15, section 6 |
| JBAF-M15-002 | Browse and install | R2 | M15, section 6 |
| JBAF-M15-003 | Configure tenant extension | R2 | M15, section 6 |
| JBAF-M15-004 | Upgrade template | R2 | M15, section 6 |
| JBAF-M16-001 | Configure calendar | R2 | M16, section 6 |
| JBAF-M16-002 | Bind SLA | R2 | M16, section 6 |
| JBAF-M16-003 | Pause and resume SLA | R2 | M16, section 6 |
| JBAF-M16-004 | Escalate breach | R2 | M16, section 6 |
| JBAF-M17-001 | Assemble release | R1 | M17, section 6 |
| JBAF-M17-002 | Approve release | R1 | M17, section 6 |
| JBAF-M17-003 | Deploy and activate | R1 | M17, section 6 |
| JBAF-M17-004 | Promote environment | R1 | M17, section 6 |
| JBAF-M17-005 | Retire and roll back | R1 | M17, section 6 |
| JBAF-M18-001 | Authenticate | R1 | M18, section 6 |
| JBAF-M18-002 | Authorize resource access | R1 | M18, section 6 |
| JBAF-M18-003 | Manage access | R1 | M18, section 6 |
| JBAF-M18-004 | Protect secrets | R1 | M18, section 6 |
| JBAF-M18-005 | Audit business actions | R1 | M18, section 6 |
| JBAF-M18-006 | Handle security incidents | R1 | M18, section 6 |
| JBAF-X01-001 | Landing page | R1 | UI/UX, section 12 |
| JBAF-X01-002 | Identity experience | R1 | UI/UX, section 12 |
| JBAF-X01-003 | Service catalogue | R1 | UI/UX, section 12 |
| JBAF-X01-004 | Transaction workspace | R1 | UI/UX, section 12 |
| JBAF-X01-005 | Accessible administration | R1 | UI/UX, section 12 |
| JBAF-X02-001 | Bootstrap environment | R1 | Engineering/operations, sections 5, 18–20 |
| JBAF-X02-002 | Validate compatibility | R1 | Engineering/operations, sections 5, 18–20 |
| JBAF-X02-003 | Enforce module boundaries | R1 | Engineering/operations, sections 5, 18–20 |
| JBAF-X02-004 | Deliver CI/CD | R1 | Engineering/operations, sections 5, 18–20 |
| JBAF-X02-005 | Monitor platform | R1 | Engineering/operations, sections 5, 18–20 |
| JBAF-X02-006 | Recover environment | R1 | Engineering/operations, sections 5, 18–20 |
| JBAF-X02-007 | Validate capacity | R1 | Engineering/operations, sections 5, 18–20 |
| JBAF-X03-001 | Onboard client | R2 | Reference packages/handover, sections 18.3, 21–22 |
| JBAF-X03-002 | Accept expense reference | R1 | Reference packages/handover, sections 18.3, 21–22 |
| JBAF-X03-003 | Accept procurement reference | R2 | Reference packages/handover, sections 18.3, 21–22 |
| JBAF-X03-004 | Accept intelligent reference | R4 | Reference packages/handover, sections 18.3, 21–22 |
| JBAF-X03-005 | Handover and pilot | R2 | Reference packages/handover, sections 18.3, 21–22 |

**Coverage totals:** 134 stories; R1: 72; R2: 39; R3: 14; R4: 9. All 402 source acceptance scenarios remain required for their assigned release unless explicitly revised by the product owner.

