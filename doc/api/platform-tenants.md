# Platform tenant setup API

Status: implemented local setup-intent creation, inventory and metadata detail; disabled by default behind the independent control-plane feature flag. No tenant activation, IAM mutation, user invitation or business permission is implemented by these endpoints. See [operator/UI guide](../tenant-setup-guide.md).

All routes require an authenticated OIDC session. Every service call requires the mapped platform role, configured recent MFA, live enabled IAM account/effective platform role, an active issuer/subject database platform entitlement and a qualified EXECUTE-only control connection. POST requires CSRF. Tenant-admin eligibility alone grants no platform API access.

Machine-readable contract: [OpenAPI](platform-tenants.openapi.yaml).

## Create a local setup intent

`POST /api/v1/platform/tenants`, `Content-Type: application/json`

```json
{
  "commandKey": "a956ad80-9169-447d-bfed-4221cb3b8f94",
  "tenantKey": "atlas-consulting",
  "tenantName": "Atlas Consulting",
  "organizationCode": "MAIN",
  "organizationName": "Atlas Main Office",
  "timeZone": "Africa/Lagos",
  "currency": "NGN",
  "administratorName": "Intended Administrator",
  "administratorEmail": "administrator@example.invalid",
  "reason": "Approved customer setup request"
}
```

Strict body limit is 10,000 characters. Unknown/duplicate fields and trailing JSON are rejected. No actor/issuer/subject, status, arbitrary capabilities or tenant ID can be submitted. Keys: 3-80 ASCII letters/digits/hyphens starting with a letter; organization code: 2-80 letters/digits/underscore/hyphen starting with a letter. Names are required, at most 160 characters; reason 1-1000; email at most 254 with a valid dotted address shape; time zone must be recognized by Java/PostgreSQL and currency by Java ISO currency data. Outer whitespace and key/code/currency case normalize before canonical JSONB comparison. No email-based identity linkage occurs.

Returns 201 on first local commit, 200 on replay, plus `Location: /api/v1/platform/tenants/{tenantId}`:

```json
{
  "tenantId": "7d637f58-0791-4a9f-9ddd-878fa6cc29c0",
  "setupId": "e05e3766-f430-42de-b076-c2f35b26f445",
  "replayed": false
}
```

This is 201 for a local intent, not a claim of accepted/delivered IAM work. Tenant state is PROVISIONING, setup state WAITING_FOR_IDENTITY_PROVISIONING. The committed result includes initial organization, tenant guard, receipt and audit; no membership, administrator assignment or invitation is created.

## Inventory and detail

`GET /api/v1/platform/tenants?query=atlas&status=PROVISIONING&limit=20`

Optional literal query at most 160 characters; status one of PROVISIONING/ACTIVE/SUSPENDED/OFFBOARDING/ARCHIVED; limit 1-50. For next page supply both returned `nextBefore` UTC timestamp and `nextBeforeId` UUID as `before`/`beforeId`, preserving the same filters. Ordering is created timestamp descending then UUID descending, with a bounded look-ahead. No export snapshot guarantee is implied. Arbitrary valid cursors still pass the same platform authorization.

Page body has `tenants`, `nextBefore`, `nextBeforeId`; tenant summaries contain `id`, `tenantKey`, `name`, `status`, `revision`, `createdAt`, nullable `setupId`/`setupState`. It excludes contact data and business records. Legacy tenants without setup records remain visible as metadata only.

`GET /api/v1/platform/tenants/{id}` returns `tenant` summary plus nullable `organizationName`, `organizationCode`, `timeZone`, `currency`, `administratorName`, `administratorEmail`; legacy tenants have null setup-specific fields. Unknown tenant returns 404. Contact information is for approved platform setup only and is not a directory or business-membership assertion.

## Errors and browser equivalent

403: unavailable platform eligibility/assignment/recent authentication or CSRF. 409: duplicate key or same command with changed input. 422: command/filter validation. 503: IAM or restricted connection unavailable, or SQL outcome cannot be confirmed. Preserve the same command key after uncertainty; replay checks authorization before returning a previous result.

Browser routes: GET `/platform/tenants`, GET `/platform/tenants/{id}`, GET `/platform/tenants/new`, POST `/platform/tenants/new/review`, POST `/platform/tenants`. Review uses an issuer/subject-owned server-session draft (30-minute expiry, at most five) and a fresh review-version token. Confirmation accepts only command key/review token/CSRF; submitted payload/actor fields are rejected. APIs accept the complete strict command directly and do not use browser drafts.
