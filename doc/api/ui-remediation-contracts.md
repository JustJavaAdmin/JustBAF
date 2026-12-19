# UI remediation contracts and operational limits

Updated 18 December 2026. Spring Boot 4.2.0 and Flowable 8.0.0 remain unchanged; no new application dependency was required.

## Request initiation

Browser start forms must submit the exact displayed `expectedVersion` UUID, the UUID `commandKey` and their selected form values. `ManagedWorkflows.start(scope,key,expectedVersion,commandKey,values)` checks the exact version under the authorization guard before creating business/engine state. The service/API rejects a new command with a stale version as 409. The browser controller deliberately redisplays a normal form response with an error message and retained values for review; JSON API responses retain the 409 status. Unsupported or newly hidden values are not silently committed. A retry of an existing command validates against its original pinned version even if activation changed.

The session API's start DTO accepts optional `expectedVersion`. Existing clients omitting it retain their current-version-at-command behavior; browser callers always send it. This preserves the original API while correcting the form/display contract. Running instances remain pinned.

## Request lists

`GET /workspace/workflows?view=all|initiated&before=<instance UUID>` uses a 25-item metadata summary and scoped keyset position. The optional `before` cursor must itself belong to the current participant scope. Summaries include reference, title, version, UTC creation time, outcome and personal assignment, without loading each object's values/forms/action history. Native engine state is read in batches; no task-execution shadow state was added.

`view=assigned&taskPage=0` uses the native assigned-task query for the selected membership and tenant, then applies organization/participant scope to metadata. It excludes the original reference workflow, which has its own persistent navigation. Task pages contain up to 25 items; page range is 0–1000. This is a live queue: completed/new tasks can change page positions. Refresh the newest page when work changes. The all-requests keyset view remains available for historical retrieval.

## Configuration browser routes

| Method | Route | Enforcement / behavior |
| --- | --- | --- |
| GET | `/admin/configuration/schemas/{id}` | `configuration.read`; exact immutable schema and related forms. |
| GET | `/admin/configuration/forms/{id}` | `configuration.read`; exact form visibility/editability and preview. Preview saves nothing. |
| GET/POST | `/admin/configuration/packages/{id}/edit` | Maker/write permission and editable lifecycle; same typed complete-content JSON contract as the API; revision checked by the release service. |
| GET | `/admin/configuration/packages/{key}/versions` | Configuration read; latest 200 published versions, exact content and active flag. |
| POST | `/admin/configuration/versions/{id}/activation` | Existing publication permission and current checker authority; changes new starts only. |

Guided bindings, route overview and scenario construction are self-hosted progressive enhancements. They never execute imported model code. Original XML/typed JSON and server validation remain authoritative. The route overview is a connected activity illustration, not a reproduction of the original BPMN-DI layout. Guided scenario fields use strings for decimal values. Numeric task patches must use quoted strings to preserve precision; existing scenario JSON bytes are retained when a new entry is appended.

## Durable browser creation commands

V7 adds `baf_command_receipt`, an immutable forced-RLS table scoped by tenant/organization/actor/UUID command. `commands::api.OnceCommands` acquires the shared guard, rechecks the requested current permission, compares operation plus SHA-256 payload hash, executes the action and stores its result in the same transaction. Identical replay returns the same result; changed content or operation with the same identity returns 409. Failed transactions retain neither new resources nor a receipt. The result is an internal redirect/reference; raw form payloads and CSRF values are not stored in receipts.

Browser schema, form, package, example and authority-grant creation use these receipts. Open a fresh form for a separate intentional creation. Other operations retain their existing revision/publication/workflow idempotency rules. This is not a new universal API idempotency-header contract; the existing API creation routes without these keys are unchanged. Production runtime grants include SELECT/INSERT on the new table.

## Authority and audit

- `GET /api/v1/authority/grants/page?query=...&before=<grant UUID>` returns an `AuthorityPage` with up to 25 items and `nextCursor`, ordered by grant reference. The search covers scoped member name, action, currency, stored state and reference; literal wildcard characters are escaped. The prior capped `/grants` array remains for compatibility.
- `/api/v1/authority/members?query=...` supports scoped active member name/reference search, capped at 200 matches. The browser searches before entering a grant. Exact-reference search retrieves a known member outside the initial roster.
- Grant representations additionally expose creation/revocation reasons, actors, revocation time and holder activity. The UI distinguishes stored status from effective status. Historical metadata remains nullable rather than fabricated. A new POST response may omit historical-enrichment fields until the stored record is read again.
- `GET /api/v1/audit/options?memberSearch=...` requires `audit.read` and returns up to 50 scoped directory labels/IDs and 100 observed scoped action values. It does not expose another organization or security-denial records. Exact audit filters remain available without JavaScript.
- Audit filters continue to accept ISO instants and also accept an explicit UTC local-date/time entry; UTC presets use ISO instants. Authority browser validity fields use UTC date/time controls; API grant validity remains the documented Instant contract.

## Recovery and authentication

Browser requests accepting HTML receive safe HTML recovery for controller-level denial/invalid/unavailable/conflict errors. Session APIs retain ProblemDetail JSON. Filter-level browser CSRF/denial recovery uses `/session/help`, which is public and never resubmits a mutation. After authentication, a saved allowed GET destination is held through workspace selection and then independently reauthorized; no external destination or submitted decision is replayed.

See [the closure register](../qa/ui-ux-closure-register.md) for exact verification and remaining interactive/performance sign-off requirements.
