# JustBAF tenant administration and provisioning implementation plan

Prepared: 19 December 2026. Status: **implementation started; access discovery, controlled platform bootstrap and local tenant setup intents implemented; IAM provisioning and business-access onboarding remain incomplete**. This is a feature implementation plan supporting the [master plan](justbaf-implementation-plan.md), not a replacement for its 134 stories or remaining release gates.

## 0. Actual implementation status - 19 December 2026

The first three implementation increments deliver administration access discovery, controlled first-platform-administrator bootstrap and protected local tenant setup intents/inventory. They do not deliver the full tenant provisioning product. No work package TA-01-TA-15 is yet fully accepted. Customer onboarding remains gated on the remaining implementation and real IAM/browser/operational qualification.

| Delivered item | Concrete implementation | Limits |
| --- | --- | --- |
| OIDC administrator eligibility | `AdministrationAuthorities` maps only recognized `justbaf_roles` values from the validated ID token to reserved Spring authorities; ignores user-info role claims and removes injected reserved authorities. Existing OIDC/PKCE, CSRF and ordinary authorities remain. | Bootstrap now additionally enforces recent configured assurance and live IAM account/role preflight. Actual realm/client-scope/MFA setup remains unqualified; token role alone never authorizes a mutation. |
| Separate application assignments | Additive `V8__administration_access_foundation.sql` creates platform entitlements and tenant-level administrator assignments with issuer/subject identity, provenance, status, revision and validity constraints. | V9 adds durable bootstrap approval/consumption, fixed-operation administrative receipt/audit and bootstrap functions. Canonical identity and general tenant-administration commands remain pending. No existing member is promoted. |
| Forced database isolation | V8 assignment tables retain forced RLS and runtime SELECT-only self-identity policies. V9/control-plane deployment adds dedicated NOLOGIN function ownership and narrow role-specific policies. Ordinary runtime receives no bootstrap EXECUTE or administrative table write permission. | The dedicated bootstrap credential is qualified at connection time and tested with actual restricted logins. V10 now adds guarded root-only tenant setup/search/detail functions and an independent control-plane configuration. Tenant-admin lifecycle commands, worker/activation and production-environment qualification remain pending. |
| Read-only live access service | `administration::api` and `AdministrationQueries` resolve current entitlement/valid assignment on each enabled query, using transaction-local identity and clearing business tenant context. Result is bounded to 101 tenant assignments. | A paginated tenant inventory/search, live IAM eligibility check and administrative commands are pending. The service is not a write-authorization port. |
| Administration entry and API | `/administration`, `/api/v1/administration/access`, and a workspace-selection link work without an active business membership. UI explains disabled, missing-role, pending-assignment and recognized-assignment states; labels are escaped. | Controlled `/platform/setup`, platform inventory/details and a two-step tenant setup intent wizard are implemented. Tenant activation, profile/lifecycle mutations, invitations, access bundles and worker UI remain pending. |
| Safe rollout default | `justbaf.administration.enabled` defaults to `false`; disabled and ordinary-user discovery do not query assignment tables. Existing datasource/realm settings, credentials and dependency versions are unchanged. | Discovery and bootstrap have separate disabled-by-default flags. Bootstrap also requires a dedicated credential, explicit recent MFA, live IAM checks and a short-lived database approval. No root/demo administrator is installed automatically. |
| Controlled bootstrap | V9 stores a singleton approval/guard, immutable issuer/subject command receipt and audit. Fixed functions consume an exact deployment-approved identity once, enforce expiry/existing-platform checks, serialize races and replay the same command atomically. A consumed approval cannot reopen. | Applies only to the first platform entitlement, not tenants or a general recovery/approval subsystem. |
| Live IAM and assurance | `identity::api` checks the trusted realm's enabled account and effective platform client role with backend client credentials before any bootstrap DB connection. Configured `acr` and recent `auth_time` are required. Redirects are not followed and provider secrets/bodies are redacted. | HTTP contract tests pass; deployed Keycloak permissions, group/composite semantics and MFA assurance still require real integration qualification. No IAM writes, invitation delivery, worker or reconciliation is delivered. |
| Setup UI/API and login | GET/POST `/platform/setup` and `/api/v1/platform/bootstrap`; strict bounded JSON/form fields, CSRF, reviewed one-time activation, explicit states and same-key uncertain-result recovery. Administrative saved GETs resume without business membership; POSTs are not replayed. | Browser visual/accessibility/UAT remains pending. Bootstrap itself creates no tenant or business membership/authority; the separate tenant setup path below now creates PROVISIONING intents only. |
| Tenant setup intents | V10 creates a PROVISIONING tenant, initial organization/authorization guard, defaults/contact setup record, canonical JSONB command receipt and issuer/subject audit atomically through fixed functions. Active platform entitlement is rechecked under a singleton guard; entitlement update/delete participates through a trigger. | No IAM identity/group, invitation, tenant-admin assignment or business membership is created. Setup stays WAITING_FOR_IDENTITY_PROVISIONING. Quota profiles, approval/onboarding readiness and activation are pending. |
| Platform inventory/detail | Bounded literal name/key search, status filtering, timestamp/UUID keyset paging and protected metadata detail, including unchanged legacy tenants. Every query uses recent qualified MFA, current IAM eligibility and a live platform entitlement. | No business records are exposed. Tenant-scoped member/directory/audit screens and consistent export/retention remain pending. |
| Tenant review UI/API | Two-step server-held draft wizard, 30-minute issuer/subject ownership, maximum five drafts, exact review-version confirmation, strict create/search/detail APIs and explicit uncertain-result retry. | Visual/accessibility/browser and real-IAM qualification remain open; saved intent is not completed provisioning. |

Verification evidence is recorded below. All 134 master-plan stories retain outstanding criteria. The next increment must implement durable IAM provisioning operations/attempts/leases/reconciliation for these waiting intents, verified initial administrator onboarding/approval, quota/default-profile readiness and guarded tenant activation. Then continue tenant-admin organization/member/invitation/access/lifecycle commands. Do not activate a waiting tenant manually or treat contact email as an identity to bypass the remaining work.

### Configuration and deployment

Follow the [bootstrap operator guide](administration-bootstrap-guide.md) and [tenant setup guide](tenant-setup-guide.md), with [bootstrap](api/platform-bootstrap.md) and [tenant](api/platform-tenants.md) API/OpenAPI contracts. Apply additive V8-V10 through the existing migration process. The trusted DBA reviews the [base control-plane role script](../justbaf-deployment/postgres/control-plane-role.sql), then [tenant provisioning grants/functions script](../justbaf-deployment/postgres/tenant-provisioning-role.sql). No deployment script, database change or IAM mutation has been executed against the user's configured application environment.

Use [the external configuration example](../justbaf-deployment/config/administration-bootstrap.example.yml). Tenant setup has an independent disabled-by-default `justbaf.administration.control-plane` configuration (restricted JDBC credential, explicit accepted assurance and recent-authentication policy). Bootstrap can and should remain disabled after consumption. All administrative SQL still uses a separate EXECUTE-only credential, without business datasource fallback or direct application-table privileges. Current IAM account/effective platform-role preflight precedes each tenant call. Existing business datasource/OIDC/secret values and dependency versions are unchanged.

New tenants remain PROVISIONING with an explicit waiting identity-provisioning state. Tenant activation, invitations, quotas, independent access approval, membership administration and general recovery remain pending. No automatic/demo administrator or permission promotion is installed.

### Work-package alignment

| Package | Actual progress after tenant setup increment |
| --- | --- |
| TA-01 | Bootstrap and tenant setup/failure/review contracts, operator/tester guides and OpenAPI delivered; full feature ADR/UX/threat review remains open. |
| TA-02 | Strict ID-token role mapping and read-only live IAM account/effective-role adapter with HTTP contract evidence; actual realm/MFA/group and least-privilege mutation qualification open. |
| TA-03 | V8 assignments, V9 bootstrap evidence and V10 tenant intent/canonical receipt/audit delivered. Canonical identity, versioned permission sources and general independent approvals remain open. |
| TA-04 | Shared qualified EXECUTE-only connection, NOLOGIN fixed-function owner, forced RLS/grants, bootstrap and tenant setup/search/detail functions delivered. V10 platform guard serializes creation and entitlement revocation; tenant guard is created before dependent setup rows. Tenant-admin scopes, membership/access/lifecycle functions and production qualification remain open. |
| TA-05 | Controlled first root and two-step first-tenant local intent UI/API delivered, including exact review version, bounded expiring session draft and safe GET login return. Actual IAM/admin onboarding readiness and tenant activation remain open. |
| TA-06 | Durable identity-mutation outbox, attempts/leases/fencing, retry and reconciliation worker not implemented. Setup is explicitly waiting, not dispatched/delivered. |
| TA-07 | Initial organization, time zone and currency recorded. Quota profiles/reservations, configuration updates and tenant/organization lifecycle commands remain open. |
| TA-08-10 | Identity directory/invitations, membership activation, bundle provenance/independent elevation and administrator handover/revocation UI remain open. |
| TA-11 | Root setup, platform inventory/search/detail and tenant review wizard delivered with real-template tests. Remaining tenant-admin UI and manual visual/accessibility/UAT qualification remain open. |
| TA-12 | Attributable immutable bootstrap and tenant setup audit records delivered; general audit explorer, metrics/drift/worker dashboard and support commands remain open. |
| TA-13 | Offboard/archive/shared-identity cleanup and recovery workflows remain open. |
| TA-14 | Existing regression plus tenant validation, UI/CSRF/review/session integrity, real restricted-role SQL concurrency/revocation/rollback/fault injection tests delivered. Real IAM/browser/load/restore/UAT gates remain open. |
| TA-15 | Root/tenant deployment/configuration/retry/tester guides delivered. Production-equivalent qualification, rollback/restore rehearsal, pilot and rollout acceptance remain open. |

No complete TA package or original story is automatically signed off by a local slice passing its automated tests.

### Implementation evidence

The previous bootstrap regression gate passed 145 tests (91 fast + 54 PostgreSQL integration) on 19 December 2026 at 15:14 Africa/Lagos. Latest full tenant-setup verification: **19 December 2026, 16:00 Africa/Lagos**, `mvn -B -ntp -Ppostgres-it verify`, **BUILD SUCCESS**. **110 fast/unit/web/module tests + 63 PostgreSQL integration tests = 173 passed**, zero failures/errors/skips, confirmed from the generated XML reports. This retains all 145 prior regression cases and adds 19 fast tests plus nine PostgreSQL tenant-setup tests. The new coverage includes shared connection/bootstrap compatibility, canonical replay/conflict, ordinary/control role denial, atomic audit-failure rollback, revocation after a guard wait, keyset/literal search, absence of access grants, exact server-reviewed draft/version integrity, session ownership, escaped form recovery and protected API/CSRF behavior.

Generated evidence: `target/tenant-setup-full-verification.log`, `target/surefire-reports`, `target/failsafe-reports` (not source-controlled). Isolated tests apply V1-V10 and both actual reviewed role scripts; user application databases/realms/secret values are untouched. Tests use PostgreSQL 19 containers and mock HTTP/MockMvc, not a deployed Keycloak/browser.

Real IAM privilege/composite/group/MFA and mutation qualification, browser visual/accessibility/performance, worker fault recovery, restore/offboarding and independent business UAT remain required acceptance gates. A passing local intent test does not prove delivered invitations or active customer onboarding.

## 1. Outcome and completion boundary

Deliver an authenticated administration interface through which an approved platform administrator can provision the first tenant, and assigned tenant administrators can configure organizations, invite/select users, activate/revoke memberships, assign approved access bundles, appoint administrators, manage supported authority and inspect provisioning/audit evidence. Routine administration must not require SQL, environment-file edits, or the Keycloak Admin Console after initial IAM/deployment setup.

The initial trust root, Keycloak client/role/mapper setup, service credentials and platform-admin entitlement are deployment/IAM responsibilities. They cannot safely be created by an anonymous self-appointment screen. Tenant administrators do not manage realm security settings or appoint platform administrators. Passwords stay with Keycloak; JustBAF never collects or displays them.

Completion requires real Keycloak integration, recovery from partial failures, production database-role/RLS qualification, end-to-end role/tenant tests and accessible UI acceptance—not just CRUD pages. Existing business access, engine pinning, financial authority, independent release approval and immutable evidence must continue to work.

### In scope

- First-platform-administrator bootstrap, first-tenant wizard and clear routing for identities with no business workspace.
- Platform tenant inventory, provisioning, metadata/defaults, quotas, suspension/restoration and controlled offboarding/archive.
- Tenant administration assignments independent of ordinary organization memberships.
- Organizations, scoped membership lifecycle, invitations, user lookup/provisioning and permission bundles.
- Tenant administrator appointment/transfer/removal with segregation and last-administrator protection.
- Backend Keycloak integration, controlled group/role assignment, required-action invitations and reconciliation.
- Reliable provisioning operations, retries, operation status, audit, operational monitoring and support runbooks.
- Integration with the existing direct authority/audit features and all current runtime authorization checks.

### Explicit exclusions

This does not introduce positions/delegation/committees, full workflow reassignment/cancellation, billing/payment collection, arbitrary realm administration, tenant-defined identity-provider URLs, hard deletion of historical evidence, provider-delivered business notifications, or the remaining R2–R4 product. Surface blocked running work during membership/offboarding operations; do not claim unsupported automatic handover. Those existing roadmap requirements remain open.

## 2. Current implementation and constraints

| Existing component | Required treatment |
| --- | --- |
| `SecurityConfig` | Recognized ID-token administrative role mapping and safe direct setup GET return now exist. Bootstrap service gates every write; retain CSRF/OIDC/PKCE and extend current authorization to each remaining command. |
| `DashboardController`, `TenantAccess`, workspace templates | Normal routing requires an active issuer/subject membership. Add a separate administration entry decision so first-tenant creation does not depend on already having a workspace. |
| `TenantScope` | Represents a verified organization membership. Do not manufacture one for a platform operator or tenant administrator who lacks that membership. |
| V1 tenant/organization/membership tables | Preserve existing IDs/history. Tenant has lifecycle states/revision; membership only ACTIVE/REVOKED; organization currently has no revision/status lifecycle. Extend through new migrations. |
| `ConfigurationPermissions` | Existing module rights come from live `baf_module_permission`, not token role names. Preserve the database source of organization/business authorization. |
| V3 forced RLS | Membership resolution uses trusted transaction-local issuer/subject and selected tenant. New administrative access must not weaken these boundaries or create recursive policies. |
| V5 guard triggers | Grant/permission mutations, membership updates/deletes and tenant-status updates serialize on the tenant authorization guard. Extend this protocol to administrative assignments, organization changes, invitation consumption and derived access. |
| Existing business audit/command receipts | Preserve membership-based business evidence. V9 adds issuer/subject bootstrap receipt/audit without fake members; extend the separate administration contract for future tenant commands. |
| Existing outbox | Has PENDING/DELIVERED/FAILED events, but no general durable IAM worker. Implement a real provisioning operation/attempt/lease/reconciliation subsystem. Enqueue alone is insufficient. |
| Local fixture | `local` seeds Alice/Helen and Bruno/Fatima; `dev` initializes engine schema only. Neither is a production tenant-administration mechanism. |

Retain Java 21, the existing stable Spring Boot/BOM policy and **Flowable 8.0.0**. Prefer the existing Spring HTTP/OAuth client stack for the Keycloak Admin REST adapter; add a dependency only if justified and compatibility-tested. Do not change user-specific database/realm settings as part of a schema or role migration.

## 3. Selected authorization design

### 3.1 Roles, assignments and permission sources

| Layer | Selected responsibility |
| --- | --- |
| Keycloak client role `justbaf-platform-admin` | Eligibility for platform provisioning/control-plane functions. It does not grant business-record visibility. |
| Keycloak client role `justbaf-tenant-admin` | Eligibility for tenant administration. A live JustBAF tenant-admin assignment is also mandatory. |
| Application platform entitlement | Explicit approved issuer/subject assignment, status, revision and bootstrap/recovery provenance. Required in addition to the platform role after bootstrap. |
| Application tenant-admin assignment | Canonical identity plus immutable tenant ID, active/scheduled/revoked status, validity, revision, grantor and approval evidence. Tenant scope is derived from this record. |
| Application permission bundles | Versioned organization-scoped business/administrative capabilities with explicit assignment provenance and effective rights. |
| Existing authority grants | Decision action, amount, currency, independent holder, validity and organization. Administrative roles never bypass these limits or self-approval rules. |

New administrative capabilities: `tenant.manage`, `organization.manage`, `membership.manage`, `invitation.manage`, `permission.manage`, `tenant-admin.manage` and `administration.audit.read`. Global tenant creation/quotas/lifecycle use platform capabilities, not a wildcard tenant permission. Use explicit delegation ceilings; tenant administrators cannot grant platform capabilities or arbitrary unregistered permission strings.

Business bundles cover the existing requester, configuration reader/author, scenario tester, release approver/publisher, authority manager and auditor permissions. An administrator is not automatically a business approver/publisher. High-privilege bundle changes and administrator appointments require independent approval; the initial administrator uses the controlled platform bootstrap approval. The requester cannot check their own request, including when they hold both roles. A platform administrator can provide the independent administrative check without acquiring business approval rights.

Organization memberships and tenant administration are separate: an admin may manage a tenant without being an employee in every organization. Existing business/authority screens still require the appropriate selected active organization membership and permissions; show a deliberate organization-access setup path instead of forging business scope.

### 3.2 Keycloak roles/groups and claims

Use the actual configured realm and a dedicated JustBAF client. Local fixture: `justbaf` / `justbaf-web`; native deployments must verify their actual issuer/client rather than assume these names.

Configure the two client roles, platform administrator group, and per-tenant administrator groups. Store immutable Keycloak group UUIDs in tenant bindings; display friendly names, but do not derive authorization from a group path, username, email, submitted tenant ID or editable user attribute. A user may administer several tenants; removing one assignment must not remove access to the others.

Create a client-role mapper for `justbaf_roles`, multivalued String, included in the ID token used by the application's OIDC login and in access tokens where needed. Restrict client role scope mappings to the intended roles. Map only recognized values to canonical Spring authorities; unknown claims do not grant access. Keep standard issuer/signature/audience/nonce validation in established Spring Security libraries. Verify actual tokens through Keycloak client-scope evaluation; role presence is not assumed merely from group setup. Keycloak documents [role claims](https://github.com/keycloak/keycloak/blob/main/docs/documentation/server_admin/topics/clients/oidc/con-token-role-mappings.adoc) and [protocol mappers](https://www.keycloak.org/admin-api/protocol-mappers); Spring documents [OIDC authority mapping](https://docs.spring.io/spring-security/reference/servlet/oauth2/login/advanced.html).

Require configured administrative MFA/step-up and recent authentication for privileged writes. Verify the deployment's actual assurance claims; do not assume a universal numeric `acr` value. Role additions require refreshed authentication before granting UI access. Roles stored in an old session are not proof of current entitlement.

### 3.3 Live revocation policy

- Every administrative command checks the current application entitlement/assignment, target scope, permission, expected revision and account/tenant/organization state.
- Before privileged IAM/admin mutation, verify the current effective Keycloak role/group eligibility through the backend adapter. Do the remote check before acquiring database locks; fail closed if eligibility cannot be established.
- Administrative reads may cache IAM eligibility for at most 30 seconds, but always recheck local assignment/status. Do not cache effective business/financial authority in the HTTP session.
- App-driven removal revokes local entitlement under the guard first, then queues IAM cleanup; a delayed IAM call must not leave app access active.
- Out-of-band Keycloak changes require event/back-channel integration where supported plus reconciliation. Define and monitor propagation delay. An operation already authorized before an external change can be in flight; do not promise cross-system instantaneous atomic revocation.
- Test disabled/deleted identities, removed client roles, group moves, stale sessions and IAM outages. Local emergency revocation must remain available to an independently authorized platform recovery operator.

## 4. Module and service boundaries

Add named public interfaces without creating Modulith cycles:

| Component | Responsibility |
| --- | --- |
| `administration::api` | Platform/tenant administrative scopes, authorization, bootstrap, tenant/org/member/access commands and query DTOs. |
| `identity::api` | Canonical identity references, current IAM entitlement checks, approved directory lookup and Keycloak provisioning adapter. No web/template dependency. |
| `provisioning::api` | Durable operation/attempt state, outbox dispatch, worker leasing, retries and reconciliation. Calls identity adapter; domain finalization uses an administration port/event without a cyclic module dependency. |
| Existing `tenant::api` | Business membership and workspace resolution. Extend it for organization/account state while preserving current public semantics. |
| Existing `security::api` | Keep financial authority/permission decisions; expose narrow administrative validation ports rather than importing internal classes. |
| Existing web module | Controllers/templates/API DTO binding only. It never constructs an administrative scope from request body fields. |

Record ADRs for bootstrap, control-plane database access, IAM reconciliation, access provenance and revocation. Validate the dependency direction with `ArchitectureTest` at each increment. Administrative approval records are authorization evidence for commands; do not introduce a second implementation of business task execution or require an already-published BPMN package to bootstrap administration.

## 5. Database model, migration and RLS

V8 implements access discovery, V9 controlled bootstrap and V10 guarded local tenant setup/inventory. Never edit V1-V10 once applied. Allocate remaining migrations starting at V11. V9 bootstrap and V10 tenant-setup receipts are distinct fixed-operation contracts; later commands need explicit versioned receipt/approval/provenance evolution, not fake membership actors or edits to applied migrations.

| Migration group | Entities/changes |
| --- | --- |
| Remaining administrative identity/control plane (V11+) | Canonical identity `(id, issuer, subject, display snapshot, state, revision)` with unique issuer/subject; extend V8 assignments with approval/provenance and full lifecycle; general platform guard and administrative approval/receipt/audit model beyond V9 fixed bootstrap. |
| Subsequent organization/access evolution | Organization ACTIVE/INACTIVE lifecycle and revision; immutable membership identity/organization keys and membership revision; versioned permission bundle definitions/assignments; explicit grant provenance; effective-permission projection; quota/profile/configuration versions. |
| Subsequent onboarding/provisioning | Invitation and acceptance records, desired-state provisioning operations, attempts, outbox links, IAM bindings/group UUIDs, scoped external resource mappings and administrative approval requests. |
| Isolation/index qualification alongside each increment | Forced RLS and indexes for new tenant tables; approved control-plane database functions/policies/grants; tenant registry read hardening preserving login membership resolution; backfill validation and query indexes. Isolation needed by earlier increments must be shipped with those increments, not deferred to a final migration. |

Essential constraints:

- UUID immutable keys; tenant-composite foreign keys on every tenant-dependent relationship; unique tenant key and tenant/organization code; no cross-tenant administrator/membership/permission association.
- Administrator assignments are tenant-level, not a boolean on a global user. Membership stays organization-specific. Staff transfers create a new membership and revoke the old one, preserving historical actor references.
- All write commands have UUID identity, canonical request hash, expected revision where applicable and attributable issuer/subject. Platform receipts must work before any organization/membership exists.
- Invitations bind to tenant, organization, intended access, expiry and authorized issuer; acceptance is single-use and revision/guard protected. Store only token digests using established secure libraries, never plaintext invitation secrets.
- New identity/account state must be respected by business workspace/permission/authority checks. No email-based automatic merging or substitution for an existing subject.
- Effective permission rows must retain assignment provenance. Backfill existing grants as LEGACY sources; revoking one bundle/source must not remove a permission still supplied by another source. Do not infer tenant-admin status from existing configuration/authority-manager rights.
- Actor snapshots and audit correlation persist independently of later membership removal. Do not force a platform actor into the existing membership-based business audit model.

### Database privilege boundary

Keep the normal runtime login non-owner/non-superuser/NOBYPASSRLS. Do not add a client-influenced `platform_access=true` GUC, disable forced RLS, or grant runtime unrestricted tenant/global DML to solve first-time provisioning.

Use a separate control-plane datasource credential with EXECUTE access only to reviewed, fixed provisioning functions. A dedicated NOLOGIN function-owner role has narrowly enumerated table privileges and role-specific RLS policies for the provisioning target. SECURITY DEFINER functions use fixed search paths, fully qualified objects, no untrusted dynamic SQL, and no PUBLIC execute. The normal runtime login cannot assume that owner or control-plane role. Production migration ownership remains separate.

Functions validate the stored active platform entitlement or scoped admin assignment, command revision/approval and allowed transition before touching rows. The actor comes from the validated server principal, never the request's claimed actor. Define typed PlatformAdministrationScope/TenantAdministrationScope; preserve the existing business TenantScope contract.

Create the platform/tenant guard before dependent records/triggers. For mixed control-plane mutations, acquire platform guard first, then tenant guards in deterministic UUID order. Keep IAM calls outside DB transactions. Extend guard participation to new assignment/projection/quota/invitation mutations, and test direct administrative SQL lock behavior. Review tenant-registry policies for recursion and login discovery; ordinary users must still discover only their own permitted workspaces.

## 6. Provisioning and lifecycle workflows

### 6.1 Initial bootstrap

1. Deployment operator provisions the realm/client/mapper, service credentials and approved initial platform role. Set bootstrap disabled by default; explicitly enable a short-lived issuer/subject allowlist for the intended operator. No public registration or first-person-to-log-in rule.
2. The authenticated, MFA-qualified, allowlisted operator can reach `/platform/setup` without a business workspace.
3. Under a singleton platform guard, create/confirm the first platform entitlement and consume a one-time bootstrap identity. Concurrent attempts must yield one result. Audit bootstrap intent, approval and completion in the platform audit store.
4. Create a tenant intent, initial organization and intended initial administrator through the wizard. Identity provisioning/invitation may continue asynchronously; retain PROVISIONING until readiness is satisfied.
5. Activate only after the initial administrator's verified identity, required onboarding, Keycloak eligibility, assignment and minimum organization configuration are ready. Invitation acceptance must have a narrowly scoped path even while normal tenant access is unavailable.
6. Mark bootstrap consumed durably and hide/deny it thereafter. Disable the deployment flag. A redeploy or retry must not reopen bootstrap or create another root entitlement.
7. Document exceptional recovery: an explicit deployment/IAM-approved recovery identity, short-lived enablement and immutable evidence. No anonymous fallback or silent default administrator.

### 6.2 Tenant and organization setup

- Platform wizard collects unique stable tenant key, display/legal profile as required, timezone/default currency, initial organization, administrator selection/invitation and an approved quota/configuration profile. Provide review-before-commit and command identity.
- Tenant states follow existing constraints: PROVISIONING → ACTIVE; ACTIVE ↔ SUSPENDED; ACTIVE/SUSPENDED → OFFBOARDING → ARCHIVED. Provisioning failure is an operation status, not an invented tenant status.
- Tenant administrators edit permitted profile fields and organizations. Stable identity keys cannot be relocated/reused. Inactive organizations deny new starts and administrative business mutations but retain history; evaluate which controlled read/recovery operations remain available explicitly.
- Platform owns quota ceilings and tenant suspension/archive; tenant admins can see usage/request changes. Count reservations for pending provisioning so concurrent invitations/activations cannot exceed limits. No unlimited default or race-prone browser-only check.
- Existing tenants above a new quota retain data; flag overage and block additional consumption according to a documented policy. Migration must not silently revoke people or delete records to fit defaults.

### 6.3 Identity lookup, invitation and membership

1. Admin selects an authorized tenant/organization; search is paginated and bounded to approved directory visibility. Do not expose the realm-wide directory to every tenant administrator.
2. Select an existing verified identity or invite a new one. Email is delivery/contact data; resolve the permanent issuer/subject through trusted authentication/provider responses.
3. Save a pending invitation/provisioning intent with intended bundle version, approver where required, expiration, quota reservation and command identity.
4. Backend creates/resolves the Keycloak user only under the approved policy, links an immutable provider ID and requests verification/password/MFA actions. It never accepts an administrator-supplied password or arbitrarily attaches an existing account by matching email.
5. Recipient signs in, completes required identity actions and accepts the scoped invitation. A forward recipient, wrong subject/issuer, expired/revoked/reused link or changed access request cannot activate it.
6. Under the tenant guard, recheck entitlement, approval, quota, account/tenant/org status and invite revision, then activate membership/assignments atomically. Redirect to the now-authorized workspace or administration page.
7. Revocation is immediate locally, preserves history and queues tenant-specific IAM cleanup where necessary. Removing one tenant membership does not disable/delete a shared Keycloak account or remove another tenant's roles.

Administrative members without business roles can still administer their assigned tenant. Access to existing authority/release/task features uses an appropriate active organization membership and explicit existing rights; administrative status alone is insufficient.

### 6.4 Delegated access and administrator handover

- Ship versioned, named permission bundles with readable capabilities. Allow only registered capabilities within the caller's delegation ceiling and authorized organization.
- Show direct/legacy/bundle contributions and the effective result before saving. Do not silently overwrite direct grants or other bundle assignments.
- Require independent approval for administrator elevation and high-privilege access bundles; recheck requester/checker eligibility and exact revision at execution. First-administrator bootstrap is the documented platform-approved exception.
- Prevent app-driven removal/expiry of the last effective tenant administrator and last platform entitlement. Require an active replacement before handover. Out-of-band IAM removal can still invalidate the last admin; detect it and expose the controlled platform recovery route.
- Financial self-grants and maker self-approval remain prohibited even when an account has administration privileges. No “tenant admin overrides approval” switch.

### 6.5 Suspension, restoration and offboarding

- Suspension updates local state under the guard before IAM cleanup. Reject new starts, decisions and normal tenant mutations; permit only explicitly authorized platform recovery/audit/metadata paths. Never use ordinary `WorkspaceAccess` as the sole route for restoring a suspended tenant.
- Restoration requires active authorized administrators, policy/quota/identity readiness and an audit reason; it does not resurrect separately revoked memberships or invitations.
- Ordinary member removal/offboarding displays active work and consequences. Emergency security revocation must remain possible without impersonating/completing the person's tasks. Show blocked-work counts and documented resolution ownership; do not invent automatic reassignment/cancellation.
- Tenant offboarding revokes access/invitations, reconciles its IAM group memberships, records outstanding work and retention/export decisions, and reaches ARCHIVED only after required control-plane actions/acknowledgements complete. Retain immutable history. No global user deletion when an identity belongs to other tenants.
- Hard erasure and automatic archived-tenant resurrection require separate approved data-lifecycle work; they are not default buttons in this feature.

## 7. Reliable Keycloak integration

Use a confidential backend-only service client and client-credentials authentication through established libraries. Configure trusted realm/admin base URLs and secret references at deployment, never from tenant-supplied URLs or browser forms. Separate tenant provisioning privileges from platform-root role administration. The service account must not grant its own capabilities, platform roles or membership in the platform-admin group.

Implement an adapter for identity lookup/create, required-action invitation, current effective client-role/group verification, managed tenant group creation/binding and tenant-specific membership changes. Read effective/composite roles rather than only direct roles. User/group/role UUIDs are server-resolved and checked against stored bindings; request bodies cannot choose an arbitrary Keycloak group or role.

Prove the actual permissions needed on the deployed Keycloak version in an isolated compatibility spike. Fine-grained administration must be tested positively and negatively; broad built-in administration roles can override fine-grained permission evaluation, so adding them is not a valid least-privilege shortcut. Reference [Keycloak administration](https://www.keycloak.org/docs/26.8.0/server_admin/) and [OIDC client credentials](https://www.keycloak.org/securing-apps/oidc-layers).

### Durable operation design

Keep administrative domain state, external operation state and delivery attempts separate:

- Operation states: PENDING → RUNNING → SUCCEEDED; transient failure → RETRY_WAIT → RUNNING; uncertain external outcome → RECONCILIATION_REQUIRED; terminal/cancelled states retain evidence. Do not report an invitation/account as ready merely because an outbox row exists.
- Persist operation intent and an outbox reference in the same local transaction. Workers use bounded batches, leases/fencing, attempt IDs, timeouts, bounded exponential backoff and provider correlation. Never hold the authorization guard while calling Keycloak.
- On lost response, reconcile by the stored operation/external binding before retrying creation or role assignment. A matching username/email alone does not prove ownership of an external identity.
- Before finalization, recheck current requested-state revision, approver, identity, assignment and tenant/org status. A late success cannot reactivate something revoked while the worker was running.
- Cancellation records the desired state; an in-flight request may still finish. Reconciliation removes only this operation's owned tenant-scoped effects, never an existing shared account or unrelated group assignment.
- Distinguish invitation requested, identity ready and delivery-confirmed status. Do not claim mail delivery when Keycloak only accepted an action-email request.
- IAM outage fails privileged preflight closed; accepted asynchronous intents remain visibly pending/retryable. Alert on stale operations, repeated failure, reconciliation backlog and entitlement drift.

## 8. UI/UX deliverables

Use the existing responsive Thymeleaf design system, self-hosted progressive enhancement, accessible forms, safe HTML recovery and server-enforced permissions. No manual UUID transcription for ordinary tasks; searchable labels and read-only technical details are required.

| Proposed screen | Required experience |
| --- | --- |
| `/administration` | Determine available platform/tenant administration independently of business membership; show clear pending/no-assignment states, not a dead-end “ask admin” message. |
| `/platform/setup` | Controlled first-time wizard, readiness checks, exact initial administrator identity, review/confirmation, operation reference and one-time completion. |
| `/platform/tenants` | Bounded tenant search/status/quotas/provisioning inventory; no automatic business-record drill-down. |
| `/platform/tenants/new` | Tenant → initial organization → administrator → profile/quotas → review → provisioning progress. Server-held draft with expiry/resume and no browser-stored credentials. |
| `/administration/tenants` | Only assigned tenants, including explicitly permitted suspended/recovery views. |
| `/administration/tenants/{id}` | Setup checklist, profile/defaults, status, administrators, capacity and actionable outstanding operations. |
| `.../organizations` | Create/edit/deactivate with revisions, impact preview and effective state. |
| `.../members` and `.../invitations` | Scoped searchable people, organization membership, access sources, invitations, resend/revoke, pending work and activation/revocation reasons. |
| `.../access` and `.../administrators` | Versioned bundles, effective permission preview, delegation ceiling, independent approval, handover and last-admin protection. |
| `.../operations` | Timeline, accepted/pending/failed/uncertain status, safe retry/reconcile/cancel and actionable support reference. |
| `.../audit` | Scoped administrative actor/change/outcome history, distinct from business/security-denial stores. |

Every screen includes loading, empty, invalid, conflict, denied, pending and successful states; explicit tenant/organization context; safe return/deep links; preserved harmless input; accessible labels, errors/focus and keyboard controls; bounded pagination; timezone-aware display; and confirmation/impact text for access changes. Preview the exact tenant/organization/identity and resulting rights before a privileged submission. Never present a hidden button as the authorization mechanism.

Update post-login routing and shared navigation. A tenant-admin role without an assignment receives “Administrator role recognized; awaiting tenant assignment” plus an authorized request/status route. Ordinary no-membership users receive invitation/access-request guidance. The optional access-request workflow only records a request; it does not approve itself or reveal unrelated tenant names.

## 9. API contracts

Use strict DTOs, selected server-verified scope, UUID `commandKey`, expected revisions and current capability checks on every mutation. No caller-supplied actor/issuer chooses the acting principal. Use 201 for local entity creation, 202 plus operation/location for accepted external provisioning, 204 for completed no-content commands, 409 for revision/state/idempotency conflicts, 422 for validation, 403 for denied capability and 404 for unavailable scoped resources. A privileged IAM preflight outage is 503 with no accepted mutation; an already accepted asynchronous intent remains 202/pending.

Proposed families:

| Family | Minimum operations |
| --- | --- |
| `/api/v1/administration/access` | Available administrative contexts, pending assignment status and allowed capabilities. |
| `/api/v1/platform/bootstrap` | Read readiness; consume controlled bootstrap once. |
| `/api/v1/platform/tenants` | Search/create; status/quotas/readiness; suspend/restore/offboard commands. |
| `/api/v1/administration/tenants/{id}` | Read/update permitted profile; versioned configuration. |
| `.../organizations` | Search/create/update/deactivate and impact preview. |
| `.../directory` | Bounded approved identity lookup without arbitrary realm queries. |
| `.../memberships` | Search, provision/reactivate/revoke, change approved organization access and effective permission preview. |
| `.../invitations` | Create/status/resend/revoke; authenticated single-use acceptance through a narrowly scoped onboarding endpoint. |
| `.../permission-bundles` and `.../assignments` | Read approved templates, create permitted version/assignment requests, approve/reject and revoke by source. |
| `.../administrators` | Appoint/approve/handover/remove within delegated scope; last-admin protection. |
| `.../operations/{operationId}` | Scoped status, safe retry/cancel/reconciliation. Never expose worker secrets or another tenant's operation. |
| `.../audit` | Bounded administration history with identity/approval/operation correlation. |

Define OpenAPI/JSON Schemas and example success/error/state-transition bodies before implementation. Keep current APIs backward-compatible. Add explicit administration receipt semantics instead of pretending the membership-based V7 receipt table can cover an operator before any tenant exists.

## 10. Implementation backlog and dependency order

| ID | Work package / concrete output | Depends on | Required exit evidence |
| --- | --- | --- | --- |
| TA-01 | Contracts, threat model, ADRs, actor/capability/state matrices and UX prototypes. | Current source/master plan. | Reviewed bootstrap, cross-tenant, IAM ownership, revocation and failure cases; route/story traceability. |
| TA-02 | Versioned Keycloak roles, scopes/mappers/groups and least-privilege service-client setup/migration. | TA-01. | Effective claim evaluation and positive/negative Admin REST permission tests on the deployed version; no live realm replacement. |
| TA-03 | Canonical identity, platform/tenant admin assignment, approval/audit/receipt schema and backfill. | TA-01. | Forward migration, uniqueness/FKs, legacy preservation and rollback-compatible deployment tests. |
| TA-04 | Typed admin scopes, route/method guards, control-plane database functions, RLS and lock protocol. | TA-02/03. | Non-owner/foreign-tenant/direct-ID denial; pre-workspace platform access works without bypassing business scope. |
| TA-05 | One-time bootstrap and first-tenant wizard's local intent/readiness path. | TA-04. | Empty database plus configured IAM root; concurrent bootstrap yields one result; consumed bootstrap never reopens. |
| TA-06 | Keycloak adapter, provisioning outbox/worker/attempts/leases and reconciliation. | TA-02/03/04. | Timeouts/429/5xx/lost response/restart/duplicate events and late-success-after-revocation tests. |
| TA-07 | Tenant/org profile, lifecycle and quotas with guarded reservations. | TA-04/05. | Uniqueness, concurrent quotas, suspend/restore and initial-org/admin readiness tests. |
| TA-08 | Scoped directory, invitations, required actions and verified membership activation. | TA-06/07. | Real OIDC subject linkage; expired/reused/forwarded invitations rejected; no cross-tenant/global-account side effect. |
| TA-09 | Versioned permission bundles, source-aware effective grants and independent admin elevation. | TA-03/04/08. | Multiple-source revoke correctness, no self-elevation/forbidden delegation, existing business permission compatibility. |
| TA-10 | Administrator handover/last-admin protection and account/entitlement revocation propagation. | TA-06/09. | Replacement readiness, last-admin concurrency, stale sessions, out-of-band IAM changes and recovery tests. |
| TA-11 | Complete administration query models, UI screens/navigation/login/onboarding and safe deep links. | TA-05 onward; design begins TA-01. | Real user journeys, bounded search/pages, preserved drafts, clear progress/retry, accessibility. |
| TA-12 | Administrative audit explorer, operational dashboard, metrics and support actions. | TA-06–11. | Accurate actor/tenant/approval/attempt evidence; secret redaction; actionable failures and drift alerts. |
| TA-13 | Offboarding/archive workflow and controlled restoration/recovery procedures. | TA-07/10/12. | Shared identity preservation, revoked access, late-worker fencing, retained evidence and blocked-work acknowledgement. |
| TA-14 | Automated contracts, real Keycloak/PostgreSQL end-to-end, security/concurrency/load/accessibility/UAT suite. | Starts TA-01; gates every package. | Acceptance matrix below; no skipped required evidence or replaced assertions with UI hiding. |
| TA-15 | Environment migration/reconciliation, operator/tester documentation, pilot and staged rollout. | TA-02–14. | Approved recovery/rollback run, no fixture dependence, feature enabled only after readiness gates pass. |

No work package is “done” merely because its table or controller exists. Each must include UI/API authorization, transactional behavior, negative tests, audit/operations, documentation and its acceptance evidence.

## 11. Acceptance and test plan

Preserve the existing 95-test baseline as a regression starting point; extend it instead of replacing it. Add a dedicated real Keycloak/PostgreSQL integration gate with an isolated seeded realm, including an instance with an existing customized realm. Use actual OIDC login and Admin REST behavior for the cross-system suite; offline claims alone are insufficient.

| Test group | Mandatory cases |
| --- | --- |
| Claims and authentication | Missing/foreign role, wrong issuer/client, composite/group role, role excluded by client scope, stale session, role addition requiring refresh, administrative MFA and malformed/unknown claims. |
| Bootstrap | Anonymous denial, allowlist mismatch, expired/disabled bootstrap, correct root with no workspace, concurrent consumption, lost response/retry, redeploy and controlled recovery. |
| Tenant creation | Duplicate keys, correct initial-org/admin linkage, pending identity actions, correct readiness, quota reservation race, partial IAM failure and idempotent completion. |
| Admin scope | Tenant A/B separation, multiple assigned tenants, arbitrary submitted IDs/actors, group rename, revoked assignment with role still present, platform metadata without business-record access. |
| Invitations/users | Existing/new identity, required action, expired/revoked/reused/forwarded token, issuer/subject mismatch, verified email handling, ambiguous directory match, safe shared-account behavior and bounded search. |
| Access | Versioned bundle sources, legacy/direct preservation, source-specific revocation, delegation ceiling, independent approval, stale checksum/revision and no financial/maker-checker bypass. |
| Lifecycle | Suspend/restore without ordinary workspace access, inactive organization, membership/account disablement, last-admin handover/race, out-of-band IAM drift, offboard with outstanding work, shared identities retained. |
| Worker/recovery | Duplicate delivery, lease expiry, fenced stale worker, 429/5xx/timeouts, uncertain result, restart, cancellation race, changed desired state, reconciliation and terminal failure. |
| Database | Migration/backfill, production non-owner role, forced RLS, function EXECUTE boundaries, owner/SET ROLE/GUC misuse denial, login discovery without policy recursion, lock ordering and immutable evidence. |
| UI/API | All success/empty/loading/invalid/conflict/denied/pending states, CSRF, escaping, exact scoped pagination, deep links, no hidden-button-only enforcement and no automatic mutation replay. |
| Human acceptance | First-time operator creates tenant/admin entirely through UI; assigned admin invites/configures a second organization/user; independent consultant repeats for another tenant without code or SQL. |
| Accessibility/performance | Keyboard/screen reader, computed contrast, 320/375/768/1024/1440 widths, 200%/400% zoom, long content, realistic IAM latency, queue backlog and authenticated p50/p95/max/query counts under an agreed budget. |

Extend [the testing guide](testing-guide.md) with tenant-admin actors, controlled bootstrap setup, numbered first-tenant/invitation/access/lifecycle/partial-failure cases and cleanup. Record real screenshots, browser/IdP versions, role configuration, database role, operation/audit IDs and results. The current unavailable browser host is an acceptance blocker to resolve, not a reason to label UI tests passed.

## 12. Migration, rollout and operational ownership

1. Ship additive schema and code with administration, bootstrap and IAM-write features disabled by default. Keep ordinary workspace/business operations compatible.
2. Inventory issuer/client IDs, native/Docker endpoints, identities, memberships, direct grants and active tenants. Verify subject mapping before backfill; do not merge by username/email or silently point native settings at the demo database.
3. Configure/migrate roles/scopes/service privileges idempotently against the existing realm. Do not recreate production realms, overwrite users/passwords, or assume realm import updates an existing instance.
4. Backfill canonical identities and LEGACY permission sources; map existing tenants to reviewed quota/configuration profiles. Explicitly approve administrative assignments; never promote every old author/auditor automatically.
5. Apply database grants and qualify the separate control-plane connection/functions with production-equivalent non-owner roles. Verify the normal runtime cannot assume privileged roles.
6. Run read-only reconciliation first, review drift, then enable controlled IAM writes in QA/pilot. Monitor operation lag, denied actions, audit integrity, quota errors and Keycloak failures.
7. Execute one-time bootstrap with the approved operator and disable it after completion. Exercise production-like restore/recovery before wider rollout.
8. Pilot one tenant, then a second tenant with shared and independent identities; obtain business, security, QA and operations acceptance.
9. Enable broader use only after all critical/high defects and required acceptance gates pass. Update the master implementation/status/closure documents with actual delivered evidence.

Rollback means disabling new administrative writes/bootstrap/dispatch and reverting compatible application code, not dropping new tables, deleting identities or replaying invites blindly. Preserve receipts/audit/operations and reconcile any in-flight IAM effects. Test the old application's ability to read migrated legacy permissions, or declare and rehearse a forward-fix-only schema cutover before deployment. Back up database and realm configuration through the approved process; restore drills must preserve issuer/subject and operation mappings.

Ownership: backend lead owns domain/transaction/RLS; IAM owner owns realm/service privilege and role propagation; frontend lead owns administrative journeys/accessibility; QA owns execution/evidence; security reviewer owns bootstrap/delegation controls; operations owns credentials, rollout, alerts, recovery and support. Assign named people before implementation starts.

## 13. Delivery schedule and completion gates

Planning assumption: two backend engineers, one frontend engineer, one QA engineer, with security/IAM/operations support. Initial envelope: **10 weeks**, subject to TA-01/02 spike results and actual throughput; this is not a committed delivery date.

| Period | Milestone and gate |
| --- | --- |
| Week 1 | ADR/contracts/threat model, UI prototypes and Keycloak least-privilege/claims spike. Do not begin broad IAM mutation before permission boundaries are proven. |
| Weeks 2–3 | Migrations/scopes/control-plane boundary and thin first-tenant bootstrap UI; empty-platform and non-owner isolation evidence. |
| Weeks 4–5 | Tenant/org/quota operations, durable IAM worker, directory/invitation/membership vertical slice with retry/reconciliation. |
| Weeks 6–7 | Access provenance/bundles, administrator handover, revocation, administration audit and lifecycle UI. |
| Weeks 8–9 | Complete negative/concurrency/recovery suite, real identity/browser/accessibility/performance acceptance, documentation and restore rehearsal. |
| Week 10 | Controlled pilot, second-tenant consultant UAT, rollout decision and operational handover. |

Definition of complete:

- The first approved administrator reaches onboarding without SQL or an existing business workspace, and bootstrap cannot be hijacked/reused.
- All tenant/organization/user/invitation/access/administrator setup in scope is usable from the UI with matching protected APIs and live scope enforcement.
- No tenant role grants cross-tenant/business-record access or overrides financial limits and independent approval.
- Partial IAM/database outcomes are visible, recoverable, idempotent, reconciled and auditable; no secrets or fabricated actor memberships appear in UI/logs.
- Existing identities, grants, requests, immutable versions, audit and deployed integrations remain compatible.
- Required automated, real Keycloak, database-role, browser, accessibility, load/recovery and independent business acceptance pass with named sign-off; no required case is silently skipped.
- Deployment defaults, first-admin setup, least-privilege credentials, migrations, rollback/forward-fix and support ownership are documented and rehearsed.

## 14. Master-plan traceability

| Existing story | Contribution and boundary |
| --- | --- |
| JBAF-M01-001 / 002 | Tenant provisioning and configuration through the control plane/UI. |
| JBAF-M01-003 / 004 | Membership lifecycle and correct organization/admin context selection. |
| JBAF-M01-005 / 006 / 007 | Suspension/restoration, guarded quotas and offboarding/archive. |
| JBAF-M02-001 / 006 / 007 | Organization lifecycle, segregation and staff-change access consequences. Positions/delegation/full task handover remain separate unfinished criteria. |
| JBAF-M18-001 / 002 / 003 / 004 / 005 | Identity assurance, scoped authorization/access administration, protected credentials and attributable evidence. Full incident operations remain separate. |
| JBAF-X01-002 / 005 | Identity/onboarding experience and accessible administration. |

These mappings do not automatically close the original stories or their three acceptance scenarios. Record exact story-level evidence and remaining criteria when work is delivered. The access-discovery, controlled-bootstrap and local tenant setup increments in section 0 are implemented; the full feature remains incomplete until the remaining implementation and gates above are complete.
