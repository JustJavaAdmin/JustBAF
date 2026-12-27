# JustBAF detailed testing guide

Version: 1.0. Prepared: 19 December 2026. Audience: manual testers, QA engineers, developers supporting fixtures, and business acceptance reviewers.

The manual walkthroughs below describe the original test plan. Use the [UI/UX closure register](qa/ui-ux-closure-register.md) for current results and the [tenant onboarding guide](tenant-onboarding-guide.md) for the updated invitation flow.

## Interface build and offline browser checks

JustBAF serves its compiled CSS, SVG icons, illustration and Plus Jakarta Sans font from the application. Maven can run the application without Node or a CDN. For UI development, use Node 20 or later, npm, Java 21 and an installed Chrome browser. Set `CHROME_BIN` to a Chromium executable to use a different local installation.

Run the following from the repository root.

```sh
npm ci --ignore-scripts
npm run build:css
mvn -B -ntp "-Dtest=InterfaceFixtures,*Test" test
npm run test:ui
```

Edit the shared Tailwind components in `src/main/frontend/justbaf.css`. Include the rebuilt `src/main/resources/static/css/justbaf.css` in the same change. Domain styles in `platform.css`, `tenant-console.css`, `configuration.css` and `business.css` are served directly. The font and license are stored beside the compiled CSS.

The fixture generator runs the application’s MVC controllers and templates with mock collaborators, sample identities and simulated outcomes. No production login, database connection or email service is required. The Playwright runner intercepts requests in a temporary browser profile. It checks navigation, accessible labels, keyboard use, layout overflow, duplicates, icons, role guidance, search and cancellation. The approval test captures the form locally without sending it. Screenshots and `results.json` go to `target/interface-checks/`. A non-zero exit signals a failed check.

For a real-user acceptance session, use separate accounts for administration and business work. Check sign-in and recent MFA, keyboard navigation and focus after errors, screen-reader announcements, zoom, and the invitation email round trip with an approved test recipient. A screenshot or automated accessibility scan alone cannot establish those outcomes.

## Contents

- [Interface build and offline browser checks](#interface-build-and-offline-browser-checks)

- [Execution packs and result rules](#1-how-to-use-this-guide)
- [Environment setup and startup checks](#2-environment-preparation)
- [Actors, data and evidence ledger](#3-actors-evidence-and-test-data)
- [Authentication and workspaces](#4-authentication-and-workspace-walkthrough)
- [Original expense reference](#5-original-expense-reference)
- [Configurable schema/forms/model fixture](#6-reusable-configurable-test-fixture)
- [Scenarios, review, publishing and versions](#7-scenarios-review-and-publication)
- [Configured requests and decisions](#8-configured-requests-and-decisions)
- [Validation boundaries](#9-form-validation-matrix)
- [Authority administration](#10-authority-administration)
- [Audit explorer](#11-audit-explorer)
- [Security/isolation cases](#12-security-and-isolation)
- [Session API walkthrough](#13-api-walkthrough-and-retry-contracts)
- [UI/accessibility and 19-finding traceability](#14-uiux-and-accessibility-acceptance)
- [Automation, recovery, performance and business acceptance](#15-automated-and-engineer-assisted-verification)
- [Troubleshooting and defect template](#16-troubleshooting-and-defect-classification)
- [Read-only database evidence](#17-optional-read-only-database-evidence)
- [Cleanup and sign-off](#18-cleanup-exit-criteria-and-sign-off)
- [Implementation references](#19-related-implementation-references)

## 1. How to use this guide

1. Select one environment lane in section 2 and verify it before creating records.
2. Prepare the users, run identifier and evidence sheet in section 3.
3. Run the smoke sequence below. Stop and resolve a blocker before continuing dependent cases.
4. Build the reusable eight-field fixture in section 6, then execute the regression sections in order.
5. Run the automated gates, engineer-assisted cases and accessibility/performance checks applicable to the release.
6. Record actual outcomes, defects, evidence and cleanup. Apply the exit criteria; do not infer manual sign-off from an automated pass.

### Recommended execution packs

| Pack | Cases / activities | Purpose |
| --- | --- | --- |
| Environment check | ENV-01 through ENV-04 | Correct database, profile, engine and identity setup. |
| First smoke | AUTH-01, AUTH-02, REF-01, REF-02, CFG-01, REL-01, REL-03, REL-04, REQ-01, REQ-02, AUD-01 | First-login, reference expense, example publication and configured execution. Existing published examples may be reused deliberately. |
| Core regression | All REF, CFG, REL, REQ and VAL cases | Authoring, lifecycle, runtime, forms and version safety. |
| Governance/security | AUT, AUD, SEC and API cases | Authority, audit, scope, permissions, validation and retry behavior. |
| UI/UX acceptance | UI cases plus the 19-finding checklist in section 14 | Browser, keyboard, screen reader, responsiveness and actual user comprehension. |
| Release evidence | OPS cases, full automated gate and sign-off sheet | Recovery, non-owner execution, performance and complete evidence. |

Case result values: **Not run**, **Pass**, **Fail**, **Blocked – environment**, **Blocked – fixture**, or **Not applicable with approved reason**. A hidden button alone does not prove server authorization. Native browser validation alone does not prove server validation. A blocked case is not a pass.

## 2. Environment preparation

### 2.1 Choose the correct lane

The source configuration was customized during development. At this guide's preparation, `application.yml` defaults to `localhost:5432/justbaf`; `application-local.yml` defaults to native `localhost:5433/justbaf` with user `postgres`; Compose publishes its separate PostgreSQL container on **15432** by default. Environment overrides can change these values. Do not rely on an older README port table instead of the actual launch configuration.

| Lane | Purpose | Fixture expectations |
| --- | --- | --- |
| A: controlled Docker QA | Recommended repeatable manual walkthrough using the supplied two-tenant fixture. Use the explicit overrides below. | Local Keycloak and `local` bootstrap; Alice/Helen and Bruno/Fatima. |
| B: existing native development DB | Test the developer's own application configuration. `dev` enables initial Flowable schema setup only. | Demo users/memberships are **not** installed by `dev`. Engineer supplies authorized identities, memberships and equivalent permissions. |
| C: automated integration | Maven `postgres-it` creates its own PostgreSQL container. | Synthetic fixtures managed by the tests; separate from A/B. |

Do not run local fixture/bootstrap or destructive/permission tests against customer or production data. Use separate browser profiles for independent actors. Use a dedicated PowerShell window for lane A so temporary environment overrides disappear when it closes.

### 2.2 Lane A: repeatable Docker fixture startup

Prerequisites: patched JDK 21, Docker Desktop using Linux containers, repository checkout, working Maven Wrapper, and available configured ports. Flowable stays at 8.0.0. Do not overwrite an existing `.env`.

1. If `.env` is absent, copy `.env.example` to `.env` and ask the environment owner to supply the three local-only secrets. Do not place real secrets in test reports.
2. From `C:\workspace\JustBAF`, execute the following in the **same PowerShell process**. `-ServicesOnly` loads `.env`, starts/checks Compose and opens its actual database. The overrides deliberately avoid dependence on the customized native datasource in `application-local.yml`.

```powershell
./scripts/run-local.ps1 -ServicesOnly
if ($LASTEXITCODE -and $LASTEXITCODE -ne 0) { throw 'Resolve service startup first.' }

$qaDatabasePort = if ($env:LOCAL_DB_PORT) { $env:LOCAL_DB_PORT } else { '15432' }
$qaHttpPort = if ($env:LOCAL_HTTP_PORT) { $env:LOCAL_HTTP_PORT } else { '19090' }
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:$qaDatabasePort/justbaf"
$env:SPRING_DATASOURCE_USERNAME = 'justbaf'
$env:SPRING_DATASOURCE_PASSWORD = $env:LOCAL_DB_PASSWORD
$env:SERVER_PORT = $qaHttpPort

./mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local'
```

3. Confirm the process reports the `local` profile, successful migrations, `ProcessEngine default created`, and successful application startup. Use the actual configured HTTP port as `BASE_URL`; normally `http://localhost:19090`.
4. Confirm local identity configuration still selects `http://localhost:8081/realms/justbaf`, client `justbaf-web`, and the existing `.env` client secret. These are the checked-in local settings at preparation. If customized, the environment owner must align them with the imported realm.
5. Do not start a duplicate application on the same port. If the application is already running with this exact configuration, reuse it and record the process/build identity.

The port must match the local Keycloak redirect registration. Changing `.env` alone does not necessarily update an already-imported realm. Have the environment owner reconcile it. Do not recreate containers/volumes merely to clear a test failure: identity container recreation can reset demo credentials, while the application database persists separately.

### 2.3 Lane B: native database

1. Record the resolved datasource host/port/database, active profile, identity realm/client and application port. Obtain configuration confirmation without exporting passwords.
2. The database must already exist. Flyway creates platform tables, not the database itself.
3. For an **intended development database** lacking Flowable tables, start once with profile `dev`:

```powershell
./mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev'
```

4. `dev` inherits the default datasource and identity configuration. If another port is intended, the owner must supply the correct `JDBC_DATABASE_URL`/datasource override before launch. Return to schema-updates-disabled operation after initialization where appropriate.
5. Have the owner provision the identities and memberships needed for testing. A valid login with no active workspace is expected until provisioning is complete. Do not mark that state as a failed local demo login.

### ENV-01 — Verify environment identity

**Steps:** Record branch/build, Java version, database endpoint (no password), active profile, base URL, identity realm, browser and dataset owner. Compare the endpoint with the selected lane. Compare application/database/tester UTC clocks before expiry-boundary cases. Open the landing page.

**Expected:** One intended application/database pair is being tested. Landing loads without private business metrics. A mismatch blocks dependent tests.

### ENV-02 — Verify database and migrations

**Steps:** Inspect startup logs. Ask the owner to confirm successful V1–V7 platform migrations and Flowable 8.0.0 engine tables. Use section 17 read-only checks if authorized.

**Expected:** No failed/checksum-repaired migration, missing database or missing engine tables. Do not delete migration history or `ACT_*` tables as a recovery step.

### ENV-03 — Verify identity reachability

**Steps:** Open `BASE_URL`, choose Sign in/Open your workspace, and inspect the destination. Confirm the expected realm and return application port before entering a test credential.

**Expected:** Expected sign-in form, no redirect loop, no certificate-interstitial bypass, no unrelated realm. Record an unexpected realm as an environment blocker.

### ENV-04 — Native-profile distinction

**Steps:** In lane B, confirm `dev` only initializes engine schema; inspect workspace availability with the provisioned identity. In lane A, confirm the two fixture tenants exist.

**Expected:** Native development is not assumed to install demo records. Lane A supplies the documented fixture; lane B requires its supplied role matrix. Do not enable the local bootstrap on a customer database.

## 3. Actors, evidence and test data

### 3.1 Local actors

These are public **disposable local fixture credentials**, not production accounts. First login requires the tester to complete the password change manually. Use the current password if it was already changed; never repeatedly reset another tester's identity.

| Actor | Workspace | Initial password | Implemented privileges |
| --- | --- | --- | --- |
| Alice | Atlas Consulting / MAIN | `local-alice-change-me` | Requester; configuration read/write; scenarios; publication; service initiation; authority management; audit read. Cannot self-approve a package or expense. |
| Helen | Atlas Consulting / MAIN | `local-helen-change-me` | Independent reviewer; configuration read; release approval; service initiation. Seed `expense.approve` NGN limit 1,000,000. No configuration write, publication, authority management or audit read. |
| Bruno | Beacon Industries / MAIN | `local-bruno-change-me` | Alice-equivalent privileges in Beacon only. |
| Fatima | Beacon Industries / MAIN | `local-fatima-change-me` | Helen-equivalent privileges in Beacon only. |

`MAIN` in this table is the organization code. The seed currently uses the tenant name as the organization display name, so a header such as `Atlas Consulting / Atlas Consulting` is valid; do not demand a literal `MAIN` label. In lane B, map these roles to the owner-provisioned equivalent accounts.

Permissions are live and organization-scoped. Same username spelling is not the application's identity key; membership uses issuer plus subject. Do not substitute accounts from another realm.

Additional fixtures must be supplied by an engineer: a signed-in identity with no membership; a revoked membership; a third independent Atlas reviewer for equal-authority ambiguity; another organization within Atlas; and large datasets. There is no implemented tenant/member/permission administration UI for provisioning these. Mark dependent manual cases **Blocked – fixture** if unavailable and run their automated equivalents.

### 3.2 Run ledger

Choose a unique lowercase run slug, e.g. `qa20261219a`. Replace that slug consistently throughout sample keys. Package/schema/form keys use lowercase letters, digits and hyphens; uppercase placeholders are not valid keys.

Record:

| Reference | Value to capture |
| --- | --- |
| RUN / BASE_URL / lane | Run slug; actual origin; A/B/C. |
| Main package key | `qa-expense-qa20261219a` |
| Schema / start form / review form IDs | Exact UUIDs from configuration inspectors/API. |
| Draft IDs and revisions | Capture fresh values after each state transition. |
| Checksums / published version IDs | Capture v1 and v2 separately; draft ID is not the published version ID. |
| Request / object / task IDs | Capture each positive and negative request separately. |
| Authority package/action/grant IDs | Use the isolated action in section 10. |
| Correlation / audit event IDs | Capture after relevant operations. |

For each case record tester, date/time/timezone, preconditions, inputs, actual result, pass/fail/blocked, screenshot/network/log reference and defect ID. Redact passwords, cookies, CSRF/OIDC tokens and `.env` contents. Do not paste entire production logs into evidence.

## 4. Authentication and workspace walkthrough

### AUTH-01 — First login and workspace

**Actor:** Alice, then Helen, Bruno and Fatima in separate profiles/sessions.

**Steps:** Open landing; sign in; manually complete the required password change if shown; choose the authorized workspace; note the header's tenant/organization. Sign out and repeat for the next actor.

**Expected:** Correct workspace only; no business access merely from successful authentication; a comprehensible no-membership state for a provisioned no-membership identity. Password-change, login and logout are actual browser acceptance, not proved by the offline test suite.

### AUTH-02 — Workspace and reference navigation

**Steps:** As Alice, follow Services, Requests & tasks, Configuration, Authority and Audit. Follow both expense-reference links. Click the brand, use Switch workspace, then re-enter Atlas.

**Expected:** Brand opens configured services. Original expense service and original requests remain explicitly reachable. Scope label is correct; active location is indicated when JavaScript is enabled. No reference request is mistaken for a missing configured request.

### AUTH-03 — Permission-dependent navigation

**Steps:** Compare Alice's header with Helen's. As Helen, try direct URLs `/admin/authority` and `/admin/audit`; try a configuration creation URL.

**Expected:** Helen can read configuration/review, but cannot manage authority/audit or create configuration. Server denial applies even when using a copied URL. HTML recovery offers safe next steps; an API request receives a suitable 403.

### AUTH-04 — Logout and session/CSRF recovery

**Steps:** Open a request form; use another tab to sign out; attempt the old form action. Separately test an expired/invalid CSRF token using API-04 or the controlled network harness. Reopen the application.

**Expected:** No unintended write or automatic replay. Browser receives sign-in/session-help/safe recovery as appropriate. Reauthentication and workspace selection are understandable. Do not treat a redirect alone as proof the attempted mutation was rejected—check the record.

### AUTH-05 — Allowed and foreign deep links

**Steps:** Copy a request URL the actor may read; sign out, open it, sign in and select its workspace. Repeat with a request URL from the other tenant.

**Expected:** The allowed GET destination continues after workspace selection. The foreign request remains unavailable; selecting another workspace does not grant participant access. No submitted decision is replayed. Record the actual identity-provider flow.

## 5. Original expense reference

This area uses `/workspace/catalogue` and `/workspace/requests`; it is distinct from the configured service store. Use these persistent reference links for every REF case.

### REF-01 — Create a reference expense

**Actor:** Alice. **Steps:** Open Expense reference service; start an expense; enter purpose `QA qa20261219a reference approve`, amount `25000.00`; submit. Record the request ID.

**Expected:** Pending request with exact NGN amount, purpose and submitted time. Alice cannot decide her own request. Submission does not authorize payment.

### REF-02 — Independent approval

**Actor:** Helen. **Steps:** Open Expense reference requests; locate the recorded purpose/reference; review details; choose Approve, add `QA reviewed qa20261219a`, confirm. Refresh as Alice.

**Expected:** Approved once; no remaining decision form; exact request/amount preserved. Further identical completion is not a second effective decision.

### REF-03 — Rejection and reason

**Steps:** Alice creates a fresh reference expense. Helen chooses Reject with an empty/whitespace reason, then supplies `QA missing receipt qa20261219a` and confirms.

**Expected:** Empty reason cannot commit; corrected rejection completes once and shows Rejected. Retained comments/selection and error guidance are usable.

### REF-04 — Validation and missing authority

**Steps:** Try blank purpose, 501-character purpose, zero/negative amount, and `25000.001`. On a fresh form try `1000000.01`, above the seed reviewer's authority.

**Expected:** Invalid data rejected with no created request. Above-authority request fails in a controlled manner because no sufficient independent reviewer is available. A browser constraint is not sufficient evidence of server validation; use the engineer/API tests where native controls prevent transmission.

### REF-05 — Two tabs and tenant isolation

**Steps:** Open one pending reference expense in two Helen tabs. Complete it in one; submit the stale tab. As Bruno, try its detail URL.

**Expected:** One effective decision; stale tab displays current state or recovery and never overwrites the outcome. Bruno cannot read the request. Do not use a configured-request URL for this reference ID.

## 6. Reusable configurable test fixture

### CFG-01 — Example smoke package

**Actor:** Alice. **Steps:** Open Configuration; select Create example draft; record returned draft. Inspect its schema/forms and mappings. Use the approve/reject example scenarios, then continue REL-01/03/04.

**Expected:** Draft configuration only; no automatic approval/publication. The helper may return an existing same-maker `configured-expense` draft, including one already published. Do not assume each click creates a clean new fixture; use the unique manual package below for repeatable regression.

### CFG-02 — Create the eight-field schema

**Actor:** Alice. **Steps:** New schema; key `qa-expense-qa20261219a`, title `QA expense qa20261219a`. Add two rows to the initial six, enter this exact definition, then register. Record schema UUID/version.

| Key | Label | Type | Required | Constraints |
| --- | --- | --- | --- | --- |
| `purpose` | Expense purpose | LONG_TEXT | Yes | Maximum length 500. |
| `amount` | Amount (NGN) | DECIMAL | Yes | Minimum 0.01; maximum 1000000; scale 2. |
| `currency` | Currency | ENUM | Yes | Options `NGN`. |
| `tripDate` | Trip date | DATE | Yes | No extra range rule. |
| `headcount` | Number of travellers | INTEGER | Yes | Minimum 1; maximum 10. |
| `overnight` | Overnight stay | BOOLEAN | Yes | Both Yes and No are valid. |
| `costCentre` | Cost centre | TEXT | Yes | Maximum length 20. |
| `reviewNote` | Review note | TEXT | No | Maximum length 200. |

**Expected:** Exact immutable schema version and inspector. All seven scalar types are represented. Date is a calendar date, not a timezone-bearing timestamp; no future-only rule is configured. BOOLEAN required means a choice is required, not that the choice must be Yes.

### CFG-03 — Reorder/remove and contextual constraints

**Steps:** On a separate unsaved schema, add a row, move it up/down and remove it. Change a field type between TEXT, DECIMAL and ENUM; inspect relevant constraints. Submit a deliberately duplicate key, then correct it.

**Expected:** Ordering and labels stay coherent; only relevant enhanced controls are shown/submitted. Invalid schema does not register. Existing entered fields survive a recoverable error. Do not alter the regression schema after registration; new saves create versions.

### CFG-04 — Create start and review forms

**Steps:** From the exact CFG-02 schema, create start form key `qa-start-qa20261219a`, title `QA start qa20261219a`; include/edit all fields except `reviewNote`. Create review form key `qa-review-qa20261219a`, title `QA review qa20261219a`; include all fields, mark only `reviewNote` editable. Record both UUIDs.

**Expected:** Start form captures every required field. Review form shows original data read-only and permits the optional note. Both refer to the same exact schema UUID. Inspect and preview each; previews save no business data. Registering a version is not a process submission.

### CFG-05 — Form error recovery

**Steps:** Attempt a form with no selected fields or invalid key. Correct it. Inspect the existing form after a new version is registered under the same key.

**Expected:** Clear validation and retained editor input/checkbox state. Original version remains immutable. New version is distinct; existing process bindings do not silently move to it.

### CFG-06 — Import the supported model

**Steps:** Import BPMN package with key `qa-expense-qa20261219a`, title `QA expense approval qa20261219a v1`, CFG-04 start form, and file [`managed-expense.bpmn20.xml`](../src/main/resources/reference/managed-expense.bpmn20.xml). Do not substitute the legacy reference model, which has different integration hooks. Fill these bindings, replacing `<REVIEW_FORM_UUID>` with the recorded review form ID.

User tasks:

```json
{
  "approveExpense": {
    "formId": "<REVIEW_FORM_UUID>",
    "assignment": "AUTHORITY_BASED",
    "authorityAction": "expense.approve",
    "amountField": "amount",
    "currencyField": "currency",
    "actions": ["APPROVE", "REJECT"],
    "outcomeVariable": "approved",
    "preventSelfApproval": true
  }
}
```

Service tasks and end outcomes:

```json
{"notifyRequester": "notification.enqueue"}
```

```json
{"approvedEnd": "APPROVED", "rejectedEnd": "REJECTED"}
```

Use guided controls if enabled, then explicitly apply and inspect generated JSON before saving. **Expected:** Validated draft; exact UUID dependencies, model inventory, service operation, end outcomes, checksum and original BPMN available. Do not infer original-designer layout fidelity from the connected overview.

### CFG-07 — Guided versus advanced input and recovery

**Steps:** On an unsaved import, change task form/assignment and end choices in the guided editor; explicitly apply; compare JSON to selections. Try malformed binding JSON; return to the editor; reselect the file and correct the data.

**Expected:** Controls generate the typed contract; old expert JSON is not silently discarded on file selection. Invalid input is not activated. Text selections survive recovery; file re-selection is explicitly required. This is a progressive enhancement, not an arbitrary-code editor.

### CFG-08 — Import rejection matrix

**Steps:** Use separate copies of the managed fixture and change one property at a time: empty/over-1-MiB file; invalid UTF-8/XML; missing task/end binding; foreign or different-schema form UUID; unsupported capability; unknown route variable; cycle/parallel construct; non-independent authority binding; wrong key format. Engineer supplies harmless DTD/script-hook rejection fixtures without file/network exfiltration targets.

**Expected:** Controlled rejection and useful error. No published version or activation appears. Actual profile supports bounded acyclic start/end/user/service/exclusive routing, not arbitrary BPMN/DMN. Model limits include 200 flow nodes and 20 ends; use generated engineer fixtures for the limits rather than hand-editing hundreds of nodes.

## 7. Scenarios, review and publication

### REL-01 — Passing approve/reject scenarios

**Actor:** Alice, on CFG-06 draft. **Steps:** Replace sample scenario data with the following test set; use today's valid date if desired. Review the task IDs/actions and run it.

```json
[
  {
    "name": "Approve QA travel",
    "startData": {
      "purpose": "QA qa20261219a scenario approve",
      "amount": "25000.00",
      "currency": "NGN",
      "tripDate": "2026-12-20",
      "headcount": "2",
      "overnight": "false",
      "costCentre": "QA-OPS"
    },
    "steps": [
      {"activityId": "approveExpense", "action": "APPROVE", "fields": {"reviewNote": "QA approved"}}
    ],
    "expectedOutcome": "APPROVED"
  },
  {
    "name": "Reject QA travel",
    "startData": {
      "purpose": "QA qa20261219a scenario reject",
      "amount": "25000.00",
      "currency": "NGN",
      "tripDate": "2026-12-20",
      "headcount": "2",
      "overnight": "false",
      "costCentre": "QA-OPS"
    },
    "steps": [
      {"activityId": "approveExpense", "action": "REJECT", "fields": {"reviewNote": "QA rejected"}}
    ],
    "expectedOutcome": "REJECTED"
  }
]
```

**Expected:** Passing report for both actions and both actual ends; state TESTED (friendly UI label may say Scenario checks passed). Capture the fresh revision/checksum. Sandbox deployments, tasks, objects and notification effects are rolled back; use OPS-02/automated evidence for database-level proof. Synthetic scenarios do not prove real reviewer authority or provider delivery.

### REL-02 — Failing/incomplete coverage and guided scenarios

**Steps:** On a fresh/editable draft, run only the approve case; then wrong activity ID, wrong outcome and invalid start data separately. Inspect retained JSON/errors. Use the guided builder to add an explicit task/action route; inspect its JSON before running.

**Expected:** Missing action/end coverage or mismatched execution cannot produce passing release evidence. A failed report leaves an untested/validated state rather than authorizing publication. Correct data can be retested. Multi-task routes are not guessed from map order. Scenarios use `startData`, step `fields`, and `expectedOutcome`, not `startValues`/`values` aliases. Scenario names must contain 1?100 characters, each scenario is bounded at 100 steps, and the maximum set is 20 scenarios; use API/automated tests for the 21st.

### REL-03 — Request independent review

**Actor:** Alice. **Steps:** After REL-01, inspect the exact schema/form/model/service/end dependencies and report, then Request review. Attempt to approve the same draft as its maker by the supported API/direct route.

**Expected:** REVIEW / Awaiting independent review, with a fresh revision. Maker cannot self-approve even if an engineer additionally grants approval permission. Editing invalidates previous test/review evidence; approved content cannot be edited.

### REL-04 — Independent approval and publication

**Actor:** Helen, then Alice. **Steps:** Helen opens the same draft, explains its start data, editable review note, independent authority rule, notification enqueue and both outcomes from the review bundle; inspect checksum/report; confirm review and approve. Alice reopens the latest draft and publishes. Record published version UUID and displayed version.

**Expected:** Independent attributable approval of exact content; then published and active for new starts. Helen cannot publish; Alice cannot bypass required review. Configured service appears in the correct tenant. Do not pass reviewer comprehension merely because the checkbox can be ticked.

### REL-05 — Illegal transitions and stale approval

**Steps:** Using a separate draft/API helper, try review before passing scenarios, approval before REVIEW, publication before approval and a stale revision/checksum. Repeat from an unauthorized role.

**Expected:** No state advancement, no engine deployment/active pointer from rejected publication. Valid stale/state conflicts ordinarily return 409; missing permission/self-approval returns 403. Browser recovery can render a normal form/error page; check persisted state rather than demanding identical HTTP status for every browser case.

### REL-06 — Edit draft and invalidate evidence

**Steps:** On a separate TESTED or REVIEW draft owned by Alice, open Edit draft; copy the complete JSON; change only its title; save. Try malformed JSON, then recover. Attempt editing approved/published content.

**Expected:** Valid edit increments revision, changes checksum and resets test/review/approval evidence to VALIDATED. Invalid JSON retains text. Approved/published edit is blocked. A new version requires a new draft; there is no “edit published content in place.”

### REL-07 — Publish v2, retain v1 and reactivate v1

**Steps:** Leave one real REQ-01 request pending under v1. Import a **new** draft with the same package key and exact dependencies/model, title ending `v2`; test, request review, independently approve and publish. Open Published version history. Start a new request; then explicitly activate v1 and start another.

**Expected:** Pending original request stays pinned to v1; new request before rollback uses v2; new request after reactivation uses v1. Existing v2 requests remain v2. Activation is permission-controlled, explained and audited. History shows up to the latest 200 published versions.

### REL-08 — Publication while a form is open

**Steps:** With v1 active, Alice opens its start form without submitting. Use another authorized session to activate v2. Submit the v1 form. Inspect the error/current version and re-review data before a second submission.

**Expected:** No silent start under a version different from the displayed expected version. API start with stale `expectedVersion` returns 409 with no object/engine write; browser redisplays the current form and recoverable input. Confirm current values before resubmission. Replay of a command already committed earlier must still return its original pinned request.

## 8. Configured requests and decisions

Use the published CFG-06 package. Unless a case changes them, enter purpose tagged with RUN, amount `25000.00`, NGN, valid trip date, headcount `2`, Overnight stay **No**, and cost centre `QA-OPS`.

### REQ-01 — Submit and identify a configured request

**Actor:** Alice. **Steps:** Services → the QA service → Start request; enter baseline data and submit; record reference/version. Open Requests & tasks → All and Requests I started.

**Expected:** One pending request, exact values/version/reference/time. Alice cannot independently approve it. Row is identifiable even when several requests share the same service title.

### REQ-02 — Assigned review and approval

**Actor:** Helen. **Steps:** Requests & tasks → Tasks assigned to me; open the recorded request; verify read-only original data; add review note and comments; Approve and confirm. Reopen as both actors.

**Expected:** One attributable approved decision, preserved comments/note and timeline. Reviewer's historical allowed fields remain visible after completion; hidden fields are not manufactured as empty controls. No payment or confirmed provider delivery is implied. The review-only note remains visible to Helen; it is not automatically exposed to Alice if outside her allowed forms.

### REQ-03 — Rejection and corrected validation

**Steps:** Alice submits a fresh request. Helen chooses Reject with blank reason; correct the error with a tagged reason, retaining selected action/comment context, then confirm.

**Expected:** No rejected decision until a nonblank reason is supplied. Final outcome Rejected; no second action form; user can understand the next state without internal engine terminology.

### REQ-04 — Repeated, concurrent and stale decisions

**Steps:** Open the same pending task in two Helen tabs; confirm in one and submit the old tab. Use API-02 for identical command replay and changed-payload conflict.

**Expected:** One effective task decision. Stale browser recovery shows current authorized data and retains safe comments; it never silently reapplies old field values or overwrites the committed outcome. Separate concurrent command IDs may conflict; they must not produce two decisions.

### REQ-05 — Protected and hidden fields

**Setup:** Create a second review form omitting purpose/costCentre, with other fields read-only and optional reviewNote editable; bind it in a separate published package.

**Steps:** Submit as Alice; inspect as Helen before/after decision and through the instance API. Engineer/API helper attempts to send an amount change or hidden purpose in the completion `values` map.

**Expected:** Forbidden values absent from the participant read model; hidden/read-only writes rejected, with task/object unchanged. Exact authorized historical review fields remain readable. Browser hiding alone is not sufficient evidence.

### REQ-06 — Pageable All/Started/Assigned lists

**Setup:** At least 26 configured requests, preferably 101 for a larger run; use an engineer-approved synthetic generator if needed.

**Steps:** Navigate older/newer All and Started pages; collect references. Use Assigned pages as Helen and compare Alice/Bruno. Complete a task, then refresh newest assignments.

**Expected:** History pages contain up to 25 unique scoped summaries, no duplicate boundary records or missing fixture records in an unchanged dataset. Assignment filter reflects current native tasks and excludes reference expenses. Live assignment queues can shift during concurrent completion; refresh before diagnosing a pagination defect. Assigned page range is 0–1000; this is not a snapshot export.

### REQ-07 — Duplicate creation intention

**Steps:** On a disposable browser creation form, double-submit under controlled slow network or replay the captured POST with the same command key. Test schema/form/package/grant/example creation, and start/completion separately. For a separate intentional creation, open a new form/key.

**Expected:** Same browser command produces one intended result; changed payload under a committed key conflicts. Scope and permission are rechecked on replay. Creation receipt behavior is **not** a universal idempotency contract for all existing JSON API creation routes. Example helper reuse is also not a general replacement for receipts.

### REQ-08 — Complete-only process

**Engineer fixture:** Supported acyclic start → INITIATOR user task → end, user action COMPLETE and end outcome COMPLETED, using exact same-schema forms.

**Steps:** Inspect generated single-task suggestions; run a correct COMPLETE scenario; independently review/publish; start and complete as initiator.

**Expected:** No forced APPROVE/REJECT assumptions. Completed outcome comes from its end binding. Record Blocked – fixture if no valid model is supplied, then attach the automated COMPLETE-suggestion evidence instead of inventing a UI modeler workflow.

## 9. Form validation matrix

### VAL-01 — Required and text boundaries

Execute each row on a fresh configured start form; repeat relevant server cases through API-03. Correct rejected values to prove recovery.

| Input | Expected |
| --- | --- |
| Required field omitted, empty or whitespace-only | Rejected; no request. |
| Purpose length exactly 500 / 501 | Accepted / rejected. |
| Cost centre length exactly 20 / 21 | Accepted / rejected. |
| Optional reviewNote blank | Allowed. |
| Review note 200 / 201 characters | Allowed / rejected when posted on its editable task form. |
| Literal `<script>alert('qa')</script>` in a permitted text value | Text is escaped on inspection/detail/timeline; no execution. Use synthetic text only. |

### VAL-02 — Exact numeric boundaries

| Input | Expected |
| --- | --- |
| Amount `0.01`, `25000.00`, `1000000.00` | Within schema range; real assignment still requires sufficient independent authority. |
| Amount `0`, `-1`, `1000000.01` | Rejected by the configured schema. |
| Amount `25000.001` | Rejected, no rounding to an accepted amount. |
| Numerically exact trailing zeros such as `25000.000` | May normalize exactly to two places; do not falsely report rejection as mandatory solely because the text has a trailing zero. |
| Headcount `1` and `10` / `0`, `11`, `1.5` | First pair accepted; latter rejected. |
| JSON numeric fields as ordinary decimal strings | Accepted when valid; expected exactness is not binary floating-point rounding. |
| Exponent/comma syntax sent directly to server, e.g. `"1e3"` / `"1,000.00"` | Rejected by ordinary-decimal contract. Browser normalization may prevent the same raw input reaching the server. |

Use a separate engineer precision fixture or the frontend contract harness for 15-integer/4-fractional-digit values; the base QA amount schema intentionally stops at 1,000,000 and scale 2.

### VAL-03 — Boolean, enum and calendar dates

**Steps:** Submit Overnight stay blank, Yes and No; send an out-of-list currency by API; try valid date `2028-02-29` and invalid `2026-02-29`/malformed date via server harness.

**Expected:** Blank required choice rejected; Yes and No both accepted. Only configured `NGN` is accepted, with case matching. Invalid calendar dates rejected. A past but valid date is not a defect here because no future-only rule was configured.

### VAL-04 — Error accessibility and recovery

**Steps:** Trigger one native validation error and one server validation error; inspect focus, summary, control association and retained data using keyboard/screen reader. Correct only the bad value and resubmit.

**Expected:** Error is understandable and reachable, permitted input retained, no false success or duplicate write. Record missing focus/association as a defect even if server rejection is correct. Not every generic package error maps to a single field; it still needs useful recovery guidance.

## 10. Authority administration

**Isolation rule:** The seed Helen/Fatima grant already permits `expense.approve` up to NGN 1,000,000. Revoking a new overlapping grant does **not** remove that seed authority. For denial/expiry tests, create a separate package using action `qa.expense.approve.qa20261219a`, with no unrelated live grants for that action/currency. Do these tests after the ordinary happy paths.

### AUT-01 — Create an isolated grant

**Actor:** Alice. **Steps:** Authority → search Helen; choose her before entering the grant. Action `qa.expense.approve.qa20261219a`; maximum `50000.0000`; NGN; effective from current UTC minus five minutes; optional future end; reason tagged with RUN. Submit once and record grant UUID. Publish a separate copy of the QA package bound to this exact action.

**Expected:** Grant is organization-scoped and currently effective; stored state, reason, actor/reference evidence and audit event are available. A 25,000 request in the isolated package assigns Helen.

### AUT-02 — Invalid grant and self-grant

**Steps:** Try zero/negative amount, over four fractional places, over 15 integer digits, lowercase/invalid currency, blank reason, unordered/past-ending validity and an inactive/foreign member UUID via the helper. Attempt the manager's own member ID.

**Expected:** Rejected without new grant/audit success. Self-grants are prohibited; an omitted self choice is not sufficient proof—verify server rejection. Expired/inactive fixtures may need engineer support.

### AUT-03 — Revoke a pending task's sole applicable authority

**Steps:** Leave a 25,000 isolated-action request pending. Alice revokes its sole covering grant with a reason; Helen attempts the open task; refresh Alice's record and audit.

**Expected:** Task remains uncompleted; no object/decision success evidence is committed. Safe denied recovery, revoked effective state and retained change reason/actor/time. Existing completed decisions remain unchanged. The app does not automatically reassign this blocked task.

### AUT-04 — Overlap, scope and ambiguity

**Steps:** In the isolated action, create two sufficient same-holder grants, then revoke one. Submit/complete using the remaining one. With an engineer-provisioned third Atlas reviewer, create equal minimum-sufficient grants for different non-initiator holders and attempt a new start.

**Expected:** Same-holder overlap is not ambiguous; revoking one leaves the other effective. Different equally eligible holders fail with a controlled assignment error and no partial request. Another tenant's grant is never a fallback; the initiator is excluded.

### AUT-05 — Scheduled/expired state and stale revocation

**Steps:** Create a future-effective isolated grant; verify Scheduled and that it cannot currently assign. Create a short-lived separate grant; verify expiry after its end instant. Open one active grant in two tabs; revoke one, then submit the stale copy.

**Expected:** Effective and stored state are distinguished. End instant is exclusive. Stale/already-revoked revocation conflicts rather than silently overwriting evidence. Unsent reason remains available where still authorized. Do not rely on an arbitrary sleep for an exact race; use the automated concurrency case.

### AUT-06 — Search and paging

**Setup:** More than 25 grants and, for the roster case, more than 200 same-organization members supplied by an engineer.

**Steps:** Search by member/action/currency/reference; page through grant results; search an exact member ID outside the initial roster. Search for literal `%`/`_`; repeat as Bruno.

**Expected:** Up to 25 grant results/page, stable reference ordering and correct scope. Member search narrows up to 200 matches. Wildcards are treated literally, not as a way to return unrelated results. Bruno cannot obtain Atlas choices or evidence.

## 11. Audit explorer

### AUD-01 — Trace actual operations

**Actor:** Alice. **Steps:** Audit → choose an action/actor and a UTC preset; find the tagged grant/revocation, process start/completion or package event. Compare recorded resource/correlation/reference against the run ledger.

**Expected:** Correct organization only, escaped metadata, actor ID and current directory label, outcome, UTC time and correlation. Examples include `AuthorityGranted`, `AuthorityRevoked`, `PackagePublished` and `PackageActivated`. Do not expect every raw event code to equal its friendly UI label.

### AUD-02 — Exact filters and UTC intervals

**Steps:** Filter one known action/resource/actor/correlation, separately and together. Set `from` to a known event's exact recorded instant; set `until` to that same instant in a separate query, clearing the other bound or choosing an earlier start. Try bad UUID/date/page limit 0 or 101.

**Expected:** Exact matching; from inclusive, until exclusive. Invalid filters are recoverable and retained. Current names are not historical name snapshots. Use controlled equal-timestamp fixtures for exact boundary proof if browser display omits needed precision.

### AUD-03 — Paging, live-feed behavior and helpers

**Setup:** At least 26 scoped events. **Steps:** Read older pages and check IDs; use a known-action choice, search an actor by name/reference, and select/copy a resource. Add a newer event between pages in a controlled session.

**Expected:** No repeated newer event above the cursor in an otherwise stable dataset; timestamp/UUID ordering handles ties. This is a live feed, not a repeatable-read export: late commits with older recorded timestamps can appear later. Helpers retain exact-filter fallback if enhancement/network fails.

### AUD-04 — Permissions and metadata limits

**Steps:** Helen opens Audit/API directly; Bruno searches Atlas references. With fixture-owner support, revoke Alice's audit permission during a session and retry. Inspect event representation.

**Expected:** Live denial/empty foreign scope as appropriate, no unauthorized labels/events. No raw model, form values, credentials or security-denial operational records in this representation. There is no audit update/delete/export UI; immutability is proved by OPS-02/automated tests, not by absence of buttons alone.

## 12. Security and isolation

### SEC-01 — Cross-tenant object and configuration IDs

**Steps:** Capture Atlas draft/schema/form/request IDs as Alice. As Bruno, use equivalent UI/API URLs. Try submitting an Atlas form dependency in a Beacon draft.

**Expected:** No readable foreign content or accepted cross-tenant dependency. Unavailable resources may return 404; permission checks may return 403. Do not require a detailed existence explanation for a foreign identifier.

### SEC-02 — Participant visibility

**Setup:** An additional same-tenant/same-organization member who did not initiate or participate. **Steps:** Attempt another person's request URL/API and list filters.

**Expected:** Not visible merely because tenant membership or configuration/audit permission exists. Record Blocked – fixture if only the two always-participating demo actors are available.

### SEC-03 — Server permission enforcement

**Steps:** Helen attempts schema/form/package creation, scenario execution, publication, activation and authority management through direct API routes; Alice attempts self-approval. Retry after a permission is removed by the fixture owner.

**Expected:** Rejected with no business change. Read permission does not imply write/test/publish/manage permission. A previously visible button or stored command receipt does not override current authority.

### SEC-04 — Strict input, CSRF and tampering

**Steps:** API helper sends an unknown DTO property, malformed/trailing JSON, duplicate form parameter, hidden/read-only field patch, missing/wrong CSRF and an attempted client-selected tenant/actor override.

**Expected:** Rejection before unauthorized effects. Some GET query extras are ignored; POST DTO extras are strict. Client tenant/actor parameters never select scope. API filter-level CSRF error shape can differ from controller ProblemDetail; test status and absence of mutation, not a fictional universal error body.

### SEC-05 — Organization/membership/tenant revocation

**Engineer-assisted:** Use an additional organization, revoked membership and suspended-tenant fixture. Remove/change authority or module permission using the shared authorization-guard protocol, then retry a waiting/completing action.

**Expected:** Scope does not cross organization; live membership/tenant/permission checks deny after revocation. Exact overlapping-transaction ordering belongs to the deterministic automated guard tests. Testers must not improvise SQL permission mutations or expose a customer environment to these cases.

### SEC-06 — Non-owner runtime and escaping

**Steps:** Run the automated non-owner test. On synthetic inputs, inspect text in cards, review source, filters, comments and timeline for escaped markup. Check HTTPS/security-header configuration only in the approved deployment environment.

**Expected:** Restricted runtime obeys forced RLS, and unscoped/foreign reads are denied; no imported code or text executes in the UI. Local HTTP does not prove production TLS/MFA/secret-management readiness. This case is functional defensive validation, not permission to attack external systems.

## 13. API walkthrough and retry contracts

All current APIs use the authenticated browser session, selected live membership and CSRF for writes. They are not bearer-token/OpenAPI-client examples. Run from an authenticated application page with a rendered form, in the correct origin and actor profile. Use only synthetic data; keep tokens/cookies out of evidence.

### 13.1 Browser-console helper

The engineer/tester may define this in the browser console. It sends only to the current application's `/api/v1/` routes and does not export session credentials:

```javascript
async function qaApi(path, {method = 'GET', body, rawBody, csrf = true} = {}) {
  if (!path.startsWith('/api/v1/')) throw new Error('Use a local JustBAF API path');
  if (body !== undefined && rawBody !== undefined) throw new Error('Choose body or rawBody');
  const headers = {Accept: 'application/json'};
  if (body !== undefined || rawBody !== undefined) headers['Content-Type'] = 'application/json';
  if (!['GET', 'HEAD'].includes(method) && csrf) {
    const token = document.querySelector('input[name="_csrf"]')?.value;
    if (!token) throw new Error('Open an authenticated application form first');
    headers['X-CSRF-TOKEN'] = token;
  }
  const response = await fetch(path, {
    method, headers, credentials: 'same-origin', redirect: 'manual',
    body: rawBody !== undefined ? rawBody : body === undefined ? undefined : JSON.stringify(body)
  });
  const text = await response.text();
  let data; try {data = text ? JSON.parse(text) : null;} catch {data = text;}
  return {status: response.status, type: response.type, data};
}
```

Browser `fetch` can expose a manually handled sign-in redirect as status 0 / `opaqueredirect`; inspect Network for the actual 302. Reauthenticate before diagnosing a business API. Use `rawBody` or quoted decimal strings for high-precision values; JavaScript numeric literals/`JSON.stringify` can otherwise round before the server sees them.

### API-01 — Discover exact resources and start

**Actor:** Alice. **Steps:** GET `/api/v1/services`; choose the QA service's published `id` and `key`. Start using the body below, replacing placeholders and using `crypto.randomUUID()` for a fresh command key. Record returned request ID and 201.

```json
{
  "packageKey": "qa-expense-qa20261219a",
  "commandKey": "<NEW_COMMAND_UUID>",
  "expectedVersion": "<PUBLISHED_VERSION_UUID>",
  "values": {
    "purpose": "QA qa20261219a API start",
    "amount": "25000.00",
    "currency": "NGN",
    "tripDate": "2026-12-20",
    "headcount": "2",
    "overnight": "false",
    "costCentre": "QA-OPS"
  }
}
```

**Expected:** POST `/api/v1/process-instances` returns 201 and `{id}`. Service summaries do not expose manifests. Supplying stale `expectedVersion` yields 409; omitting it retains the API's current-version-at-command behavior. Browser forms always send it.

### API-02 — Read, complete and replay

**Actor:** Helen. **Steps:** GET `/api/v1/process-instances/<ID>`; use its actual actionable task ID and object revision in a completion body. POST `/api/v1/process-instances/<ID>/completion`; replay the identical body/key, then change comments under the same key.

```json
{
  "taskId": "<ACTIONABLE_TASK_ID>",
  "action": "APPROVE",
  "comments": "QA qa20261219a API reviewed",
  "expectedRevision": 0,
  "commandKey": "<NEW_DECISION_UUID>",
  "values": {"reviewNote": "QA exact review note"}
}
```

**Expected:** 204 once and idempotent unchanged replay while visibility/authority still permit it; changed-payload reuse conflicts. Do not hard-code revision 0 after an edit. Revoked authority must still block replay. Start replay returns its original request/version, not a new process.

### API-03 — Server validation matrix

**Steps:** Repeat VAL cases as explicit bodies, plus unknown field `unexpected`, invalid action, absent command/revision, protected `amount` completion patch and invalid UUID. Test strict schema/form/package DTOs using [their contract](api/configurable-automation.md).

**Expected:** Normally 422 for controlled validation, 400 for framework-level binding errors such as malformed path UUID, 403 for access denial, 404 for unavailable scoped resources and 409 for state/revision/idempotency conflicts. No unauthorized partial write. A browser validation recovery page can intentionally be 200; verify its error and unchanged persisted state.

### API-04 — Missing CSRF and wrong role

**Steps:** Repeat a valid write with helper option `csrf: false`, then with an invalid CSRF header in a controlled request. Try the same permitted management path as Helen.

**Expected:** CSRF write rejected without mutation; role denial remains even with a valid token. Do not include `_csrf` as an unknown JSON DTO property; supply the existing token through the supported header. Never disable CSRF to make a test pass.

### API-05 — Contract inventory and safe boundaries

Exercise a valid read/write and a denied/invalid variant for each relevant implemented family:

| Family | Implemented paths / expected success |
| --- | --- |
| Schemas/forms | GET collections and IDs under `/api/v1/configuration/schemas` / `forms`; POST creation 201. |
| Package drafts | GET collection/ID; POST create 201; PUT `packages/{id}` with `{revision, blueprint}` returns revised draft. |
| Package lifecycle | POST `packages/{id}/tests`, `/review`, `/approval`, `/publication` with current revision/checksum as required. Tests return report; publication returns version; review/approval return 204. |
| Activation | POST `/api/v1/configuration/versions/{id}/activation` → 204 if permitted. |
| Requests | GET `/api/v1/services`, `/process-instances`, `/process-instances/{id}`; POST starts 201/completion 204. The API full-instance list remains capped at 100; it is not the browser summary paginator. |
| Authority | GET `/api/v1/authority/members?query=...`, `/grants`, `/grants/page?query=...&before=...`; POST `/grants` → 201; POST `/grants/{id}/revocation` with `{expectedRevision,reason}` → 204. |
| Audit | GET `/api/v1/audit/events` with exact filters/limit/cursor; GET `/api/v1/audit/options?memberSearch=...`. |

Use [authority](api/authority-administration.md), [audit](api/audit-explorer.md) and [remediation](api/ui-remediation-contracts.md) contracts for payloads and bounds. Do not assume all JSON creation endpoints use browser command receipts, expose machine authentication, or support arbitrary header aliases.

## 14. UI/UX and accessibility acceptance

Run with actual supported browsers; code/rendering tests and the small frontend harness do not replace these cases. Record browser/OS/device/viewport/zoom, screenshots and the actor's role. Use current supported Chrome, Edge and Firefox; include Safari/iOS only if in the deployment audience.

### UI-01 — Complete journey and location comprehension

**Steps:** A tester unfamiliar with implementation follows sign-in → workspace → original and configured submission → review → audit, using navigation rather than stored URLs. Ask them to explain the current workspace, required action, outcome and next step.

**Expected:** Both reference destinations and configured work remain findable; no misleading status or owner/action ambiguity. Record assistance/time needed; a working URL alone is not a usability pass.

### UI-02 — Visual controls and contrast

**Steps:** Inspect Authority revoke and Audit clear controls on white, header actions on navy, default/hover/focus/disabled states, readable badges, long text, amounts, previews and error cards.

**Expected:** Controls never disappear into their surface; text remains legible; state is conveyed by words as well as color; hierarchy/spacing/alignment remain coherent. Verify normal-text contrast at least 4.5:1 and applicable large-text threshold 3:1 using computed colors, guided by [W3C contrast guidance](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum). Do not round a near-threshold failure upward.

### UI-03 — Keyboard and focus

**Steps:** Use only Tab/Shift+Tab/Enter/Space/arrows from landing through forms, native selects, disclosures, guided editor buttons and pagination. Trigger errors and move/add/remove schema rows. Navigate the model's scroll region.

**Expected:** Visible focus on light/dark surfaces; logical order; no trap; labels/touch targets remain understandable; useful error focus and field links. All essential operations remain possible without a mouse. Log enhancement-specific failures separately from server correctness.

### UI-04 — Screen reader and form semantics

**Steps:** Use the approved screen reader to read headings, workspace navigation, each scalar type, read-only data, required/error states, model alternative inventory, busy feedback and pagination. Perform a corrected submission.

**Expected:** Correct names, values and required/error associations; read-only fields are not falsely announced as editable inputs; updates and results are understandable without visual cues. Consult [W3C error identification](https://www.w3.org/WAI/WCAG22/Understanding/error-identification) and [labels/instructions](https://www.w3.org/WAI/WCAG22/Understanding/labels-or-instructions). Do not mark WCAG conformance from this checklist alone.

### UI-05 — Responsive, long content and zoom

**Steps:** Check 320, 375, 768, 1024 and 1440 px widths, especially the tablet header breakpoint; repeat at 200%/400% zoom. Use long tenant/service names, validation text, UUIDs, many fields and open authority evidence. Test portrait/landscape where relevant.

**Expected:** No lost action or unintended page-wide horizontal scroll, readable order and contained diagram/code scrolling. Reference links, scope, sign-out and active location remain usable. Capture before/after screenshots of any defect.

### UI-06 — Slow network, duplicate action and history navigation

**Steps:** With synthetic data and browser network throttling, submit a creation/scenario/decision; try another click; navigate back/forward after the result; reopen a fresh form. Test one lost-response/retry through the supported harness.

**Expected:** Clear busy state; button is not permanently disabled after history navigation; one intended committed result under the same browser command. User is told to review current data after a conflict. A generic timeout must not be treated as proof that nothing committed—inspect the command/request before retrying.

### UI-07 — Enhancement fallback and exact scenario data

**Steps:** With JavaScript enabled, use guided bindings/scenarios and inspect generated contract keys/values. Add a scenario to existing JSON with a high-precision numeric token in an approved precision fixture/harness. Then disable JavaScript only in the tester's browser session and reopen already-created forms/review/search routes.

**Expected:** Guided scenarios use exact strings for new decimal inputs and preserve existing JSON text; numeric advanced patches require quoted strings. Without enhancement, server-rendered forms, advanced JSON, exact filters and activity/source alternatives remain available; do not expect dynamic add-row buttons or client diagrams to work. Server authorization/CSRF/receipts still apply.

### 14.1 Trace the original 19 findings

| Review finding | Walkthrough evidence |
| --- | --- |
| UX-01 controls | This guide UI-02, AUT/AUD browser controls. |
| UX-02 displayed version | REL-08, API-01/02. |
| UX-03 reviewer completeness | CFG-06, REL-04. |
| UX-04 recovery | AUTH-04, REQ-04, API-04. |
| UX-05 navigation | AUTH-02, guide UI-01. |
| UX-06 request identity/paging | REQ-01/06. |
| UX-07 guided authoring | CFG-03/07, REL-02, guide UI-07. |
| UX-08 browser feature coverage | CFG-04/05, REL-06/07. |
| UX-09 scenario suggestions | REL-02, REQ-08. |
| UX-10 retention | CFG-05/07, REQ-03/04, AUT-05. |
| UX-11 accessibility | VAL-04, guide UI-03/04. |
| UX-12 authority clarity | AUT-01 through AUT-06. |
| UX-13 audit retrieval | AUD-01 through AUD-04. |
| UX-14 pending/duplicates | REQ-07, guide UI-06, OPS-02. |
| UX-15 efficiency | REQ-06, OPS-04. |
| UX-16 identity/deep links | AUTH-01/04/05. |
| UX-17 responsive/location | Guide UX-01/05. |
| UX-18 language | REL-04, REQ-02/03, guide UI-01/02. |
| UX-19 historical fields | REQ-02/05. |

## 15. Automated and engineer-assisted verification

### OPS-01 — Reproduce the automated gates

From the repository root:

```powershell
./mvnw.cmd -B -ntp test
./mvnw.cmd -B -ntp -Ppostgres-it verify
```

**Expected:** Build success; zero failed/error/skipped required tests. The last complete recorded baseline is **55 fast + 40 PostgreSQL integration tests = 95**; compare current source/report counts and explain changes rather than failing solely because a newer build adds tests. Integration deliberately fails without Docker. It must not be “passed” by excluding PostgreSQL cases. Fast tests use offline identity/H2 and do not prove PostgreSQL RLS.

Reports: `target/surefire-reports/TEST-*.xml` and `target/failsafe-reports/TEST-com.justjava.justbaf.PostgresExpenseIT.xml`. Capture command, commit/build, elapsed time, environment and result. Do not run `clean` against an actively used target/classes-based application; stop/restart the test application deliberately or use an isolated checkout.

Optional Node frontend checks, when Node is available:

```powershell
node --input-type=module -e "import('./scripts/verify-frontend-contracts.mjs').then(m => console.log(m.verifyFrontendContracts()))"
```

Expected: six syntax checks and four executable scenario-contract checks. Node was not on this workspace shell PATH during prior verification; a supplied Node runtime ran them. Missing Node is a frontend-check environment blocker, not permission to invent a pass. The small DOM adapter is not a real browser/layout/accessibility test.

### OPS-02 — Atomicity, engine/evidence and deterministic races

**Engineer-assisted steps:** Run/review `PostgresExpenseIT` cases for start/completion rollback, failed publication rollback, sandbox rollback, immutable schema/manifest/audit, command receipts, authority revocation versus waiting completion, direct SQL guard participation and non-owner RLS execution.

**Expected:** Failure retains neither partial business/engine/audit/outbox state nor a successful command receipt; required denial evidence can survive separately. Race ordering is coordinated by the tests, not inferred from two fast clicks. Use the explicit tests rather than editing production SQL or killing random Java/Docker processes.

Useful method anchors: `failedPublicationCannotActivateOrRetainPartialEngineDeployment`, `configuredCompletionRollbackPreservesTaskAndObject`, `creationReceiptsAreAtomicIdempotentAndRejectDifferentPayloads`, `creationReplayStillRequiresCurrentPermissionAndSerializesConcurrentCalls`, `revocationWinsAgainstWaitingTaskCompletion`, `directAdministrativeSqlParticipatesInTheGuard`, and `rowLevelSecurityBlocksUnscopedAndForeignReadsForNonOwner`.

### OPS-03 — Application restart and persistence

**Steps:** With owner approval in the disposable environment, leave a request pending, record active version/grants, stop only the identified test application, restart against the same database and log in again. Separately stop/restart the same Compose containers without deleting volumes or recreating identity storage.

**Expected:** Migrations validate, engine starts, request/version/evidence persist and authorized actor can continue. Required schema initialization remains separate from production runtime credentials. A database reset or recreated identity container is not a persistence test.

### OPS-04 — Measured authenticated performance

**Precondition:** Agree the release's page/command latency budget, concurrency, network conditions and dataset sizes with the QA/product owner. Without an agreed target, record measurements but do not issue a performance pass.

**Steps:** Test 1/25/100+ scoped requests, realistic history depths and multiple users. Measure authenticated service/list/detail/authority/audit pages and submit/decision latency; capture query counts, warm/cold runs and at least median/p95/max over the agreed sample. Repeat with concurrent completion and slow network. Test scenarios separately from ordinary UI response times.

**Expected:** Agreed budget met without per-row full object/form/history loading in browser summary lists, cross-tenant mixing, timeouts, duplicate actions or stale permission caching. Record native task-page live-queue limits. Local anonymous 200/302 timings and a test-container pass are not capacity acceptance.

### OPS-05 — Business-owner acceptance

**Steps:** An independent process owner configures or reviews the supported process for Atlas, then a consultant repeats the same supported structure in Beacon using Bruno/Fatima and different fixture records. Explain all service effects and both outcomes without Java changes.

**Expected:** Independent approval, correct tenant-specific actors and exact version behavior; no shared/foreign records. Capture assistance needed and business-owner acceptance. Provider delivery, procurement, positions/delegation, DMN, AI and the full roadmap are not silently assumed implemented.

## 16. Troubleshooting and defect classification

| Symptom | First checks / disposition |
| --- | --- |
| Database `justbaf` does not exist / 3D000 | Record resolved host/port/profile; database must exist on that exact server. Compose database readiness does not validate a separately configured native endpoint. Owner provisions the correct DB. |
| `expenseService -> runtimeServiceBean -> processEngine` fails | Capture deepest `Caused by`; inspect engine tables and schema policy. `dev` can initialize an intended development DB; no automatic production schema update or table deletion. |
| No workspace after valid login | Check lane, issuer/subject and active provisioned membership. `dev` does not seed fixtures. |
| Demo credentials fail or password change repeats | Check current fixture password and realm lifecycle. Container recreation can reset identities; do not reset another tester's account blindly. |
| Service absent | Distinguish unpublished package, wrong selected organization and missing initiation permission. Published fixture reference is separate from configured services. |
| No reviewer / ambiguous reviewer | Check exact action, currency, amount, effective intervals, organization, independent active holder and all overlapping grants. Seed grant may still authorize the holder. |
| Scenario fails | Check exact form UUID/schema, required data, visited task order, allowed actions, fields and actual bound ends; synthetic tests are not real authority/provider tests. |
| Browser shows validation with HTTP 200 | Can be intentional recovery; inspect message and database state. API conflict status may differ. |
| API helper gets 0/HTML instead of JSON | Check `opaqueredirect`, expired session, selected membership, current origin and CSRF token; inspect Network. |
| Guided editor/diagram absent | Check JavaScript console, asset status, CSP and fallback mode; do not disable server protection to restore an enhancement. |
| Request missing from normal list | Check reference versus configured area, filters, pagination, participant scope and tenant. |
| Notification not received | Only enqueue is implemented. Confirm pending request/outbox evidence; provider delivery is not a supported promise. |

Severity guidance: **S1/blocker** for unauthorized data/effects, wrong-version commitment, duplicate effective financial decision, corruption or inability to start the agreed environment; **S2/major** for a blocked core authorized journey or unusable critical control; **S3/minor** for recoverable usability/presentation defects; **S4/improvement** for a non-blocking enhancement. Align final severity with project policy and actual impact, not solely HTTP status.

Defect template:

```text
Title / severity:
Case ID / linked original UI review finding:
Build / environment lane / profile / BASE_URL:
Browser / OS / viewport / zoom:
Actor / tenant / organization (no password):
Preconditions / fixture IDs / current revisions:
Exact numbered reproduction steps:
Expected result:
Actual result / persisted-state check:
Time / timezone / safe correlation or resource reference:
Screenshots / sanitized network and root-cause log references:
Frequency / affected roles / workaround:
Retest build / result:
```

## 17. Optional read-only database evidence

Only an authorized engineer uses the selected **test** database. Credentials stay in the owner's secure connection setup. These queries verify readiness; they do not grant runtime access or change data.

```sql
SELECT current_database(), current_user, now() AS database_time;
SELECT version, description, success
FROM flyway_schema_history ORDER BY installed_rank;
SELECT to_regclass('public.act_ge_property') AS flowable_properties;
SELECT name_, value_ FROM act_ge_property WHERE name_ LIKE 'schema.%';
```

Run the final query only if the table exists. PostgreSQL migrations and Flowable schema version are different version systems. A migration owner's broad read is not proof of runtime RLS. Runtime isolation must be checked with the deployment non-owner role and transaction-local context using the approved automated test/procedure, not by disabling RLS.

For manual request/audit/outbox/receipt confirmation, have the engineer use the selected tenant context and the recorded synthetic resource IDs. Never mark outbox rows DELIVERED, delete receipts or mutate evidence merely to make a test green. Do not include a reusable superuser connection string in the execution report.

## 18. Cleanup, exit criteria and sign-off

### Cleanup

- Preserve the run ledger and evidence before cleanup. Use unique keys and purposes so repeated runs do not collide with old drafts, versions or requests.
- Complete disposable pending tasks where appropriate. Authority revocation can leave work blocked; there is no implemented automatic reassignment/cancellation console. Record leftovers for the fixture owner.
- Restore engineer-modified permissions/membership/tenant/authority fixtures through the approved guarded procedure. Do not alter or revoke seed grants as a casual reset.
- Close test browser sessions. Close the dedicated PowerShell window to discard temporary process environment overrides.
- Stop only identified test services if requested. `docker compose stop` preserves state. Do not delete volumes, immutable evidence or migration history as routine cleanup. No general tenant reset/delete UI is implemented.

### Release/UX exit criteria

1. Intended environment and fixture inventory verified; all mandatory cases have evidence and an accountable result.
2. Required automated gates succeed with no unexplained failed/error/skipped tests.
3. All four original P1 UI defects have been retested in actual user journeys, not merely inferred from source changes.
4. No unresolved S1/S2 defect; any lower-severity exception has a named owner and approved impact/rationale.
5. Authenticated identity, role/tenant isolation, visual, keyboard/screen-reader, responsive/zoom and measured performance acceptance are complete for the agreed audience/environment.
6. Business owner accepts supported process behavior; notification/roadmap limitations are understood.
7. Fixture changes and remaining records are documented. A blocked case or unimplemented future feature is not silently waived into a pass.

Sign-off record:

| Item | Result / owner / evidence |
| --- | --- |
| Build / date / environment / browser matrix | To be completed by tester. |
| Smoke / core / governance / negative cases | Pass, fail or blocked with references. |
| Automated suite and frontend contracts | Commands, report locations, counts and environment. |
| 19 UI finding acceptance links | Each linked finding's actual retest result. |
| Identity / accessibility / responsive / performance | Named reviewer, evidence and unresolved gates. |
| Business-owner acceptance | Name/role, date and supported scope. |
| Open defects / approved exceptions | IDs, impact, owner and decision. |
| Cleanup / fixture restoration | Owner and remaining synthetic records. |
| Final decision | Approved / approved with explicit exceptions / not approved; signature/date. |

## 19. Related implementation references

- [Implementation plan](justbaf-implementation-plan.md) and [implementation status](implementation-status.md).
- [UI/UX review](qa/ui-ux-review.md), [closure register](qa/ui-ux-closure-register.md) and [decision validation evidence](qa/decision-validation-register.md).
- [Configurable API contracts](api/configurable-automation.md), [authority](api/authority-administration.md), [audit](api/audit-explorer.md) and [UI remediation contracts](api/ui-remediation-contracts.md).
- [Developer setup](../README.md), [runtime database grants](../justbaf-deployment/postgres/runtime-role.sql), [managed model fixture](../src/main/resources/reference/managed-expense.bpmn20.xml), and [PostgreSQL integration cases](../src/test/java/com/justjava/justbaf/PostgresExpenseIT.java).

The full 134-story application roadmap remains broader than this implemented-feature guide. Unsupported parallel/loop/multi-instance/message/timer/DMN execution, positions/delegation/committee rules, provider workers, procurement/documents/SLA, dashboards and AI require their own future implementation and acceptance. Do not report a nonexistent screen as a regression of a delivered feature, and do not use this guide as evidence that those release gates are complete.


## Administration access foundation (19 December 2026)

The access-discovery path is read-only. Controlled first-platform-administrator bootstrap is covered separately below; tenant provisioning remains pending. See [the administration plan's actual implementation status](tenant-administration-implementation-plan.md). No existing fixture identity is automatically an administrator. Run these browser cases in an isolated test environment; their presence here is not execution evidence.

| Case | Steps | Expected result |
| --- | --- | --- |
| ADM-001 Disabled rollout | Keep `justbaf.administration.enabled=false`. Sign in with no business membership and open `/administration` from workspace selection. | Page explains that administration is being prepared; no create/invite/access-write controls appear. `/api/v1/administration/access` returns `enabled:false`, `platformAssigned:false`, empty tenants. |
| ADM-002 Authentication required | In a private browser with no session, visit `/administration` and `/api/v1/administration/access`. | Existing OIDC sign-in is required; no assignment names are exposed anonymously. |
| ADM-003 Missing role | In isolated QA enable discovery after V8/runtime SELECT grants. Use an ordinary authenticated identity. | Administrator-role guidance appears; no tenant names/entitlements or provisioning actions are shown. |
| ADM-004 Eligibility without assignment | Configure the actual client-role mapper, assign the tenant-admin role to a QA identity, refresh login, leave application assignments absent. | ?Awaiting administrator assignment? appears; the role alone creates no tenant/workspace/business permission. |
| ADM-005 Assigned identity | Using reviewed isolated database fixtures only, install separate A/B issuer/subject assignments, enable discovery and sign in as each mapped identity. | Each sees only their own valid active assignments. Foreign issuer with matching subject, revoked or future/expired assignments are unavailable. HTML-special characters in labels render as text. Do not create production entitlements manually for this test. |

Automated coverage: `AdministrationAuthoritiesTest`, `AdministrationQueriesTest`, `AdministrationWebTest` and `AdministrationIsolationIT`. The last test uses a disposable PostgreSQL container and verifies forced RLS under a non-owner/NOBYPASSRLS role, including denied insert/update/delete of platform rights. Run `mvn -B -ntp -Ppostgres-it verify` (or the Maven wrapper when available). No existing application database or live realm is used by these database tests. Full bootstrap/invitation/lifecycle/IAM worker, real-Keycloak end-to-end and visual/accessibility UAT cases remain blocked until their implementations and environment are ready.


## Controlled platform-bootstrap walkthrough (19 December 2026)

Use the [operator guide](administration-bootstrap-guide.md) and [API contract](api/platform-bootstrap.md) in an isolated qualification environment. These are manual acceptance instructions, not a claim that browser or actual Keycloak acceptance has passed. Existing users/tenants must not be reset. The first platform entitlement does not create a tenant workspace.

| Case | Walkthrough | Expected result/evidence |
| --- | --- | --- |
| BOOT-001 Default denial | Leave administration/bootstrap disabled; authenticate with no workspace; visit `/platform/setup`. | Disabled explanation; no activation form; POST denied. No new entitlement/receipt/audit. |
| BOOT-002 Approved first operator | Migrate V9, qualify separate roles/credentials and real IAM/MFA. Approve the exact issuer/subject using the 15-minute deployment script. Open setup unauthenticated and complete real OIDC/MFA. | Return directly to setup without workspace selection; READY review form. Record browser/realm/client/assurance qualification evidence without tokens/passwords. |
| BOOT-003 Activate once | Confirm activation with CSRF. Review confirmation and `/administration`. | One platform entitlement, one immutable receipt/audit with exact actor and approval reference; consumed state. No business membership or authority created. Disable bootstrap afterward. |
| BOOT-004 Actor/assurance denial | In separate resettable test fixtures, try missing role, wrong issuer/subject, missing/wrong/expired/future authentication assurance and password-only login. | No activation accepted. Wrong approved identity never reveals the other operator. Confirm configured MFA assurance cannot be obtained without MFA. |
| BOOT-005 Current IAM denial/outage | After a valid login, remove effective client role, disable/delete the user or deny/fail the service-client reads. Then submit with current session. | Current role/account denial is 403; unavailable preflight is 503. No SQL bootstrap accepted on failed preflight. Provider bodies/secrets absent. |
| BOOT-006 Retry and uncertainty | Simulate a dropped response after committed bootstrap in an isolated network test. Retry the exact command key; try another key. | Same key returns the existing result with no extra evidence; new key conflicts. HTML 503 preserves key and correct status; never assume failure implies rollback. |
| BOOT-007 Race and expiry | In independent isolated fixtures, race two activation commands, or let approval expire before activation. | Exactly one race winner; expired request creates nothing. Record operation/receipt/audit references and counts. |
| BOOT-008 Privilege boundary | Test with ordinary runtime and restricted control login, then deliberately supply an overprivileged control credential in isolated QA. | Runtime cannot execute bootstrap; control cannot modify/read application tables directly or assume owner; unsafe credential fails 503. Production ordinary login cannot belong to either control role. |
| BOOT-009 No reopen or replay on login | After consumption, redeploy/re-enable flags and attempt approval again; separately save an unauthenticated POST and sign in. | Consumption persists; deployment approval refuses reopen. Saved POST never executes. Immutable audit/receipt updates/deletes are rejected. |
| BOOT-010 Accessibility and recovery | Review every setup state with keyboard/screen reader, narrow widths and zoom; rehearse approved credential/recovery/rollback procedures. | Focus, headings, form labels/errors and retry behavior usable; no secret leakage. Record screenshots and named acceptance. General lost-root recovery remains an open release gate, not a reset-singleton workaround. |

Automated classes: `ControlledPlatformBootstrapTest`, `KeycloakEligibilityTest` (mock HTTP, not actual Keycloak), `PlatformBootstrapWebTest`, `WorkspaceLoginSuccessHandlerTest` and `BootstrapControlPlaneIT` (isolated PostgreSQL, actual restricted logins and deployed function/role script). Run `mvn -B -ntp -Ppostgres-it verify`. Keep the prior administration access-discovery cases and existing business regression cases in scope.


## Platform tenant setup walkthrough

Use an isolated qualified environment and the [setup guide](tenant-setup-guide.md). These are manual acceptance instructions, not executed browser/real-IAM sign-off. No customer database or realm is reset by automated tests.

| Case | Steps | Expected result |
| --- | --- | --- |
| TEN-001 Disabled and access boundary | Keep the control-plane flag false; open inventory. Then qualify it in QA and try ordinary/tenant-admin-only accounts and stale MFA. | Disabled explanation by default; enabled inventory/write requires current approved platform access. No tenant metadata leaks to denied identities. |
| TEN-002 First setup review | As approved platform operator with recent MFA, open Prepare tenant setup. Enter valid tenant/org/contact/zone/currency/reason, review and edit. | No UUID transcription. Exact values shown before save; no database intent before confirmation. Contact email is not an identity or role assignment. |
| TEN-003 Save pending setup | Confirm the reviewed server draft. Inspect detail and permitted administrative evidence. | One PROVISIONING tenant, initial organization/guard, waiting setup, canonical receipt and attributable audit. No membership/admin/authority grant or invitation. |
| TEN-004 Validation and escaping | Use invalid keys, unknown zone/currency, malformed email, blank/long fields and HTML-special names. | 422 feedback preserves harmless input and draft reference; text is escaped. API rejects unknown/duplicate/trailing/oversized JSON and actor/status fields. |
| TEN-005 Review/session integrity | Review a draft in two tabs with different values; submit the earlier review token. Try another identity/session's draft or an expired/evicted draft. | Changed/expired/unowned draft conflicts before create. A confirmation cannot substitute client payload for the server-reviewed version. At most five drafts, 30-minute expiry. |
| TEN-006 Replay/conflict/uncertainty | Retry same key/payload after a lost response; retry changed values or duplicate stable key. Simulate DB unavailability. | Same result once; changed/duplicate input conflicts. 503 retains draft/key/review token. Inspect inventory before starting another request if session state was lost. |
| TEN-007 Live revocation and races | Remove IAM role/disable account before submission; revoke local entitlement while a command waits for the platform guard. Race same key. | No stale-session authorization. Pending command rechecks local entitlement after guard. Same-key race creates one intent/audit. Record evidence without secrets. |
| TEN-008 Inventory and legacy data | Search names/keys including literal percent, filter statuses and page using returned links. Inspect a preexisting tenant without a setup record. | Bounded non-repeating keyset pages and preserved filters. Existing status/membership unchanged; legacy detail explains absence of setup data. No business records appear. |
| TEN-009 Database isolation and rollback | Use normal runtime/control credentials against table/owner/EXECUTE boundaries; inject an audit failure in isolated QA. | No direct table/owner bypass; ordinary runtime cannot execute control functions. Failure rolls back tenant, org, guard, receipt and setup together. |
| TEN-010 UI/operations acceptance | Walk all states with keyboard/screen reader, mobile widths/zoom, realistic IAM latency, session restart and deployment rollback. | Usable labels/focus/errors/review/retry, clear pending status and retained evidence. Actual IAM/browser/load/restore and activation/worker tests remain independent release gates. |

Automated classes: `PlatformTenantServiceTest`, `PlatformTenantsWebTest`, `TenantSetupControlPlaneIT`, plus existing module/bootstrap/workflow suites. Run `mvn -B -ntp -Ppostgres-it verify`. Do not manually activate a waiting tenant or link contact email to a subject to bypass the remaining IAM/approval/activation work.
