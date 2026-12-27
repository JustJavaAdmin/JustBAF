# JustBAF

Business Automation Framework Solution. The repository now includes a configurable schema/form/package/runtime path alongside the original tenant-aware Expense Approval reference, on Java 21, Spring Boot 4.2.0 and Flowable 8.0.0. [The implementation plan](doc/justbaf-implementation-plan.md) records delivered behavior, verified limits and remaining release gates. R1 and production readiness are still in progress.

## Run locally on Windows

Requirements: patched JDK 21, Docker Desktop with Linux containers, and available localhost ports 15432, 8081 and 19090. PostgreSQL uses 15432 to avoid interfering with an existing local database; override it with `LOCAL_DB_PORT` in `.env` if needed. The local HTTP port is configurable with `LOCAL_HTTP_PORT`; Keycloak's local redirect registration follows it when its disposable container is recreated. The Maven Wrapper downloads its pinned distribution/dependencies on first use.

```powershell
Copy-Item .env.example .env
# Edit .env: supply three disposable local-only secrets.
./scripts/run-local.ps1
```

Open `http://localhost:19090`. Choose **Open your workspace**, sign in through local Keycloak, select the authorized workspace and start an expense. Secrets in `.env` are ignored by Git. Existing `application.yml` connection/identity values are preserved; the `local` profile overrides them for the disposable local stack. Never enable local bootstrap against a customer database.

## Database does not exist

`FATAL: database "justbaf" does not exist` / SQLSTATE `3D000` means the reached PostgreSQL instance has no database of that name. Flyway migrates an existing database; it does not create the database itself.

The configurations intentionally select different instances:

| Launch | Database | Identity / HTTP |
| --- | --- | --- |
| Default profile | `localhost:5433/justbaf`, unless `JDBC_DATABASE_URL` overrides it | Existing application settings; HTTP 9090 |
| `local` profile | Docker `localhost:15432/justbaf`, unless `LOCAL_DB_PORT` overrides it | Local Keycloak; HTTP 19090 |

For the supplied local development environment, run `./scripts/run-local.ps1` from the repository. It loads `.env`, starts/checks the local services, verifies that the actual database can be opened and launches with the **local** profile. An IDE launch does not automatically use this script or load `.env`. In IntelliJ, select active profile `local` and supply `LOCAL_DB_PASSWORD` and `LOCAL_OIDC_SECRET` from your existing `.env` to that run configuration, plus optional local port overrides. Start the services with `./scripts/run-local.ps1 -ServicesOnly` first. Avoid launching a second application on port 19090 if the script-launched application is already running.

If you intend to use your own PostgreSQL on port 5433 instead, connect to that server's existing `postgres` maintenance database using its administrator credentials and create the missing database with `CREATE DATABASE justbaf;`. Use the intended database owner/permissions for that environment. Engine schema provisioning is a separate prerequisite: the default profile disables automatic Flowable schema creation. For disposable development only, explicitly enable `FLOWABLE_SCHEMA_UPDATE=true` for initial engine setup; production uses the migration procedure and restricted runtime role. Do not point the local fixture profile at a customer database or delete an existing volume to resolve this error.

## Flowable processEngine cannot start

`expenseService -> runtimeServiceBean -> processEngine` is a dependency chain, not the underlying cause. Read the final `Caused by` messages. If the selected database has no Flowable tables and engine schema updates are disabled, the engine cannot initialize even though the platform Flyway migrations succeeded.

For **your own development PostgreSQL**, select active profile **`dev`** in IntelliJ, or run:

```powershell
./mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev'
```

The `dev` profile inherits your current datasource, credentials, OIDC and HTTP settings; it only enables Flowable schema creation/upgrade. It does not enable the synthetic local fixture bootstrap. Verify the intended host, port and database before running. If the intended database is supplied through `JDBC_DATABASE_URL`, retain that override. The existing `local` profile also enables schema updates but has its own datasource/identity/bootstrap settings; do not assume it selects the same database as the default profile.

After successful initialization, the default profile can run against that database with schema updates disabled. Production continues to require explicit Flowable 8.0.0 schema provisioning with the migration identity; never use `dev` to initialize a customer/production database. Do not delete `ACT_*` tables, migration history or volumes to resolve an engine startup failure. If tables already exist or the error persists, diagnose the deepest exception rather than assuming this cause (permissions, an incompatible schema or another configuration error may be involved).

## Configure and publish a process

1. Sign in as **alice** (Atlas) or **bruno** (Beacon), select that workspace, and open **Configuration** at `/admin/configuration`.
2. Select **Create example draft**. This registers actual schema/start-form/review-form versions and a bound BPMN draft; it does not approve or publish it. Alternatively, create your own schema/form versions and import a supported BPMN model with user/service/end bindings.
3. Open the draft, review its activity inventory and bindings, run the synthetic approve/reject scenarios, then select **Request review**. All configured task actions and end events require passing coverage.
4. Sign out and sign in as **helen** (Atlas) or **fatima** (Beacon). Open the same package in Configuration, review its checksum/evidence and approve it independently.
5. Return as the maker/publisher and select **Publish approved version**. The service becomes available at `/workspace/services`; the original fixed fixture remains at `/workspace/catalogue`.
6. Submit a configured request. The independent reviewer can act at `/workspace/workflows`, with current authority rechecked and an attributable timeline recorded. New publication or previous-version activation does not change a running request's pinned package.

These privileges are synthetic **local-profile** setup only. Production grants must be provisioned deliberately; employees are not automatically consultants or publishers. New scalar schema/form versions are immutable. The schema editor supports additional rows without embedding custom code; complex mappings and service execution remain limited to the documented profile.

Local synthetic identities require a password change on first sign-in:

| Workspace | Requester | Initial password | Approver | Initial password |
| --- | --- | --- | --- | --- |
| Atlas Consulting | alice | local-alice-change-me | helen | local-helen-change-me |
| Beacon Industries | bruno | local-bruno-change-me | fatima | local-fatima-change-me |

Only this local fixture installs its reference package automatically. Its authority-based reviewer has an illustrative NGN 1,000,000 limit; self-approval is blocked. This is a test fixture, not a customer authority policy or maker/checker publication implementation. Keycloak's local development identity store is disposable: recreating its container resets demo identities. Application/database data persists in the named PostgreSQL volume.

`docker compose stop` stops the local services without deleting data. `docker compose down` removes the containers, retaining the PostgreSQL volume. Do not remove volumes unless you explicitly intend to discard local data.

## Verify

```powershell
./mvnw.cmd clean test
./mvnw.cmd -Ppostgres-it verify
```

The first command checks module boundaries, model preparation/import security, scalar/decimal validation, authority boundaries, rendered configuration/dynamic forms, strict API/CSRF behavior and real Flowable/local JDBC transaction rollback using H2. H2 does not establish PostgreSQL isolation correctness.

The `postgres-it` gate starts an isolated PostgreSQL 19 container and applies all seven Flyway migrations. It covers the original/configured execution paths, independent review, sandbox/action/end coverage, immutable configuration, protected fields, live authority and revocation concurrency, scoped audit/search/pagination, displayed-version conflicts, command receipts, summary/assigned-task pages, pinning/activation, transaction rollback, second-tenant reuse and non-owner grants. It fails when Docker is unavailable instead of silently skipping evidence, and does not connect to the application's customer database.

## Current boundaries

The UI remediation adds exact schema/form inspection and previews, complete review dependencies and a connected route overview, guided bindings/scenarios with advanced JSON fallback, editable-draft and published-version/activation screens, explicit expense-reference navigation, paged identifiable requests and a dedicated assigned-task view. Authority includes searchable records/effective states/change evidence; audit includes actor/action lookup and UTC presets. Browser creation forms use durable command receipts, and start forms check the displayed package version before committing. See [remediation contracts](doc/api/ui-remediation-contracts.md).

The latest full gate passes **95 tests**. Six JavaScript syntax and four scenario-contract checks passed separately through the available Node runtime; `scripts/verify-frontend-contracts.mjs` exports `verifyFrontendContracts()` for reproduction. These are not a real browser or accessibility run. The [UI/UX closure register](doc/qa/ui-ux-closure-register.md) records delivered corrections and the remaining authenticated visual, keyboard/screen-reader, responsive/zoom, identity and performance acceptance. Full UI/UX sign-off is still pending browser access.

Local Alice and Bruno can open **Audit** to inspect business audit metadata within the selected organization. Search exact action/resource/actor/correlation values and a UTC time range, then page through older evidence. This requires a separate `audit.read` permission. The live feed excludes form values and security-denial records; snapshot exports and full retention/incident operations remain future work. See [audit explorer contracts](doc/api/audit-explorer.md).

Local Alice and Bruno can open **Authority** in the workspace navigation to grant another active colleague financial decision authority or revoke a grant with a reason. UTC effective dates and expected revisions are enforced. Both workflow paths use the same live authority checks. Revocation preserves completed decisions; other overlapping grants remain independent. See [authority administration contracts](doc/api/authority-administration.md). Positions, delegation, membership/permission administration and automatic task reassignment remain future work.

Implemented interfaces include the public/identity/workspace foundation, Configuration Studio, schema/form registration, supported BPMN import, scenario/review/publication controls, dynamic service requests and decision timelines. Session-authenticated `/api/v1` endpoints use the same scoped services; see [the implemented API guide](doc/api/configurable-automation.md). Business changes, Flowable task completion and evidence/outbox writes join the core transaction. No external financial operation or notification provider is invoked.

The current managed profile supports acyclic start/end/user/service/exclusive routing, INITIATOR/COMPLETE or independent AUTHORITY_BASED approval/rejection, seven scalar field types and local notification enqueue. End outcomes are explicitly bound and tested. Request lists are capped at 100; schema/form lists at 200. Advanced object/form features, organization/position/delegation administration, visual BPMN/mapping editors, release promotion/retirement/templates, event consumers/delivery, durable integrations/procurement, SLA, dashboards and AI remain required work. See the plan's section 0 for the aligned scope.

## Production prerequisites

The `prod` profile requires explicit datasource, separate migration credentials and OIDC environment variables, secure cookies and disabled automatic engine schema updates. Provision Flowable 8.0.0 schemas through the approved engine migration procedure before starting the runtime. Apply platform Flyway migrations with the migration role; provision a separate non-owner, non-superuser, NOBYPASSRLS login using [the runtime grant script](justbaf-deployment/postgres/runtime-role.sql). The startup guard rejects a privileged runtime database role. Local bootstrap is disabled in production.

The Compose stack uses a superuser database role solely for disposable development/migration. Production credentials, immutable image digests, database backup/restore drills, global revocation/step-up, complete release governance, load/security/accessibility qualification and deployment readiness gates remain required. Do not deploy the local profile as production.

See [implementation status](doc/implementation-status.md) and [validation evidence](doc/qa/decision-validation-register.md) for completed work, measured checks and outstanding gates.

For planned tenant provisioning and administration through the UI, see the [tenant administration implementation plan](doc/tenant-administration-implementation-plan.md). A read-only `/administration` entry and access-discovery API now exist, disabled by default through `justbaf.administration.enabled=false`. Tenant provisioning, invitations and access-management commands remain pending; Keycloak role assignment alone does not create tenant membership. See the plan?s actual implementation status and deployment prerequisites before enabling discovery.


## Controlled first-platform-administrator setup

The first-platform-administrator bootstrap UI/API is implemented behind separate disabled-by-default administration/bootstrap/IAM flags. It requires a dedicated EXECUTE-only database credential, exact time-limited deployment approval, current Keycloak platform role and recent qualified MFA. Follow the [bootstrap operator guide](doc/administration-bootstrap-guide.md), [API contract](doc/api/platform-bootstrap.md) and [actual implementation status](doc/tenant-administration-implementation-plan.md). Do not reuse the business datasource credential or enable this before the deployment/IAM qualification gates. Tenant provisioning, invitations, tenant lifecycle and general access-management commands remain pending.


## Platform tenant setup intents

Approved platform administrators can prepare/review/save a tenant setup and browse its administrative readiness through `/platform/tenants`. This uses additive V10, a separate disabled-by-default `justbaf.administration.control-plane` configuration and the reviewed tenant provisioning function-role script. Follow the [tenant setup guide](doc/tenant-setup-guide.md) and [API contract](doc/api/platform-tenants.md). It works with bootstrap disabled after root activation. New tenants stay PROVISIONING and waiting for identity provisioning: no Keycloak identity/group, invitation, tenant-admin assignment, membership or business access is created yet. Existing tenant/workflow behavior remains in scope for regression testing.
