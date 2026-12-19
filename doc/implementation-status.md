# Implementation status

Updated 18 December 2026. This is the implementation record accompanying [the comprehensive plan](justbaf-implementation-plan.md).

## Delivered increments: foundation, configurable automation and direct authority

- Java namespace standardized to `com.justjava.justbaf`; Spring Boot 4.2.0, Flowable 8.0.0 and Modulith 2.2.0 wired into the existing Maven application. Maven Wrapper 3.10.2 verified. Dependency families are BOM-managed; Flowable is explicitly pinned.
- Module APIs for workspace access, expense commands, evidence, security denials and model inspection; Modulith verification checks internal access and cycles.
- PostgreSQL Flyway migrations for tenants, organizations, issuer/subject memberships, scoped authority, authorization guard, immutable audit, outbox, reference releases, requests, task actions and rollback-independent denial evidence. Platform tenant RLS policies and production runtime-role grant script supplied.
- OIDC/PKCE web login, CSRF, restrictive content security policy, live membership-derived tenant scope and transaction-local database context. Workspace selection is reauthorized; no browser-supplied tenant ID is trusted.
- Expense reference: exact tenant definition/version, independent sufficient-authority reviewer, immutable release identity, authorized participant reads, idempotent start/completion, request-hash conflicts, revision checks, rejection reasons and live authority recheck. Equal minimum-authority ambiguity fails with a controlled configuration error.
- Business object snapshot, engine start/completion, audit and outbox share a verified transaction. Separate denial evidence can survive rollback. Outbox events remain pending; delivery workers/providers are not implemented.
- Responsive shared navy/teal CSS and Thymeleaf shell, public landing, workspace picker, catalogue, request list, validated expense start form, detail and reviewer decision form. Template tests cover escaping, CSRF, field tampering and error recovery. These checks are not a WCAG certification or visual usability assessment.
- Docker Compose for disposable PostgreSQL 19/Keycloak 26.8.3, generated/ignored local secrets, synthetic two-tenant identities and local-only reference installation. Local defaults use database port 15432 and HTTP port 19090, preserving existing services on standard ports.
- Production configuration requires explicit identity/database/migration credentials, secure cookies, disabled engine auto-DDL and non-owner/non-superuser/NOBYPASSRLS runtime identity. Local reference bootstrap is profile-gated and disabled in production.
- Pinned GitHub Actions workflow runs the wrapper verification and PostgreSQL gate. Dependabot update configuration preserves the Flowable pin. The workflow has been authored locally; execution on GitHub is not asserted.

### Increment 2: configurable execution

- Added scoped configuration/test/review/publication/initiation permissions and public `objects`, `repository`, `release` and `workflow` APIs.
- Added V4 migrations for immutable scalar schemas/forms, participant-scoped JSONB objects/revisions, package drafts/review evidence, immutable manifests/prepared XML, activation pointers and generic workflow/action records. Updated non-owner runtime grants.
- Implemented deterministic `managed-v2` preparation with approved task/service/end hooks; no imported arbitrary code. Explicit end-event business outcomes and passing scenario coverage prevent a last task action from masquerading as process outcome.
- Implemented a separate rollback-only Flowable sandbox with simulated local effects, every-action/end coverage, failed-test reports, revision invalidation and independent checksum-bound review/publication. Deployment/activation rollback and running-version pinning are tested.
- Added Configuration Studio, schema field controls, immutable form selection, BPMN/binding import, scenario/results and review/publication actions. Added dynamic runtime forms for all seven scalar types, published services, participant requests and immutable decision timelines.
- Added strict, CSRF-protected session APIs. Employee responses exclude raw manifests/engine definitions and filter object fields to the participant's current/historical forms. Read-only/hidden submission, stale revision, revoked authority and self-review are rejected.
- Proved the same configured process for a second tenant with different actors and no core changes. Outbox notification requests remain queued; external delivery/invocation workers are still unimplemented.
- Added [ADR-002](adr/ADR-002-configurable-runtime.md), [implemented API contracts](api/configurable-automation.md), and the implementation plan's section 0 for exact limits/next work.

### Increment 3: shared direct authority and administration

- Both execution paths use the public AuthorityService for minimum-sufficient independent assignment and live completion checks. Duplicate grants for one holder do not create false ambiguity; currency, organization, active holder and statement-time validity remain mandatory.
- V5 adds ACTIVE/REVOKED state, revisions and creation/revocation metadata. Database triggers serialize grant mutations, membership updates/deletes, module permission mutations and tenant-status changes through the authorization guard. Earlier migrations remain unchanged.
- Added `/admin/authority` and scoped session/CSRF APIs for listing grants/members, granting another active colleague authority and reasoned, revision-checked revocation. Audit and mutations commit or roll back together. Local Alice/Bruno receive the separate `authority.manage` permission.
- Added [ADR-003](adr/ADR-003-direct-authority-administration.md) and [authority API contracts](api/authority-administration.md). Positions, delegation, membership/permission management, automatic reassignment and idempotent grant creation remain pending.

### Increment 4: scoped business audit explorer

- Added the `audit::api` reader over existing immutable evidence, requiring live `audit.read` and explicit tenant/organization scope for every query.
- Added exact action/resource/actor/correlation and half-open UTC time filters with timestamp/UUID keyset pagination, default 25 and maximum 100 events per page. V6 adds supporting indexes; runtime grants now permit forced-RLS audit reads.
- Added responsive `/admin/audit` event cards, labeled filters, current actor labels with permanent member IDs, escaped evidence, validation recovery and older-event navigation; `/api/v1/audit/events` exposes the same bounded metadata page.
- Local Alice/Bruno receive audit permission. Security-denial records, form data and raw package artifacts are excluded. Snapshot exports, retention/legal holds, incident operations and complete capture/accessibility/UAT evidence remain pending. See [audit API contracts](api/audit-explorer.md).
- V6 applied to the existing local database; updated startup and anonymous audit page/API redirects passed. The application remains available on port 19090. Authenticated browser and visual/manual acceptance remain unverified.

### Increment 5: UI/UX remediation

The [closure register](qa/ui-ux-closure-register.md) maps all 19 review finding areas to implementation and evidence. Changes include expected-version submission, contrasting controls, safe HTML/API recovery, complete review dependencies, inspectors/previews, advanced draft editing and activation, reference navigation, paged lightweight requests/assigned tasks, authority/audit search helpers, guided authoring and durable browser creation receipts. V7 adds immutable scoped receipts; `commands::api` preserves transaction/permission rules. Full interactive and measured performance sign-off remains pending; see the [contracts](api/ui-remediation-contracts.md).

## Validation

Use `./mvnw.cmd clean test` and `./mvnw.cmd -Ppostgres-it verify`. Test artifacts are written to `target/surefire-reports` and `target/failsafe-reports`. [The validation register](qa/decision-validation-register.md) records the precise scope and limits of the checks.

The latest wrapper verification passed at **16:57:00 Africa/Lagos on 18 December 2026: 55 core/web/architecture tests and 40 PostgreSQL integration tests, zero failures/errors/skips**. It includes prior workflow/authority/audit cases plus displayed-version conflicts/pinning, creation receipts/replay/rollback/concurrency, scoped summary/assigned-task pagination, inspectors, browser recovery and retained input. Six frontend syntax and four scenario-contract checks passed separately. Runtime was Oracle JDK 21.0.2 on Windows 11 with Docker Desktop/Linux containers; production must use a supported security-patched JDK 21 distribution.

Live checks also returned HTTP 200 for the landing page, HTTP 302 for the local OIDC redirect with PKCE S256, and HTTP 200 for Keycloak's sign-in form with the configured return port. The application is available locally at `http://localhost:19090/`. Browser automation was unavailable, so full interactive sign-in and visual/responsive inspection are not claimed.

After increment 3, V5 applied successfully to the existing local database and the updated application started on port 19090. Landing and the shared configuration CSS returned 200; anonymous authority page/API requests returned 302 to sign-in. This verifies startup and the anonymous boundary, not an authenticated browser management journey.

## Remaining release gates

The [review](qa/ui-ux-review.md) remains the historical snapshot. Its [closure register](qa/ui-ux-closure-register.md) records remediation and outstanding visual/authenticated, assistive-technology and performance acceptance. Automated verification does not waive those gates.

Phase 0 and R1 remain incomplete. The configurable nucleus now exists for a bounded profile alongside the fixed compatibility reference. Existing plan/story release assignments remain unchanged; an implemented baseline does not close unfulfilled advanced/negative/recovery criteria.

| Next workstream | Required implementation and gate |
| --- | --- |
| Finish Phase 0 evidence | Prepared hooks and a bounded profile now pass automated tests. Still required: actual external Designer exports/licensing, full threat model, durable wait/early-result spike and complete resolved dependency/SBOM/license inventory. |
| Tenant/organization administration | Direct grant/revocation administration and shared guarded AuthorityService now exist. Complete provision/invite/membership/permission/suspend/offboard/quotas APIs and UIs, effective positions/responsibilities, delegation/acting capacity, reassignment and full acceptance evidence. Synthetic local identities remain fixtures. |
| Configurable objects/forms | Scalar schema/form versions, patches/revisions and form-scoped read/write controls exist. Extend to relationships, search/archive, drafts, conditions/calculations/repeating data, lookup/mapping AST, preview and schema migration; preserve the legacy fixed slice until migration acceptance. |
| Repository/bindings | Import/preparation, typed primary-object user/service/end bindings, inventory and scenarios exist. Extend to visual viewer/editor, partial drafts, re-import diff, capability/mapping SDK and broader explicitly tested BPMN/DMN constructs. |
| Release governance | Independent review/checksum approval, immutable manifest/prepared artifacts, atomic embedded deployment/activation and old-version activation exist. Complete promotion, deployment operations records, template install/upgrade, deprecation/retirement and migration tooling. |
| Full R1 task experience | Generic task forms, immutable decision timelines and a scoped audit explorer exist. Complete candidate claim/release, modeled return/rework, reassignment and missing-holder operations, remaining audit capture/retention/export criteria, basic notification delivery, branded identity and all remaining R1 ACs. |
| R2 integrations/procurement | Capability SDK, tenant adapters/external IDs, durable invocation/outbox/inbox workers, fencing, waits, early/duplicate result handling, provider reconciliation, compensation, DMN, documents, channels, SLA, committees and two-adapter procurement acceptance. |
| R3 intelligence/governance | Discovery product, advanced policy/waiver/impact management, event projections/rebuild, reproducible metric definitions, dashboards/drill-down/export. |
| R4 governed AI | Separate current-stable Embabel/Spring AI worker, privacy-qualified model gateway, authorized retrieval/tools, budgets, deterministic verification, evaluations, human review and manual fallback. |
| Production readiness | All story AC traceability, current dependency/security/container/secret scans, immutable image digests, real sign-in/MFA/logout E2E, visual/accessibility/usability review, backup/restore, load/failure/HA evidence, runbooks, independent consultant UAT and named support ownership. |

Continue in dependency order using the comprehensive plan. Do not replace its 134-story scope with this smaller reference fixture, treat test-container success as production readiness, or activate unattended external financial effects before the durable reconciliation workstream passes.
