# Controlled platform bootstrap API

Status: implemented, disabled by default; actual deployment/IAM/browser qualification remains pending. The [operator guide](../administration-bootstrap-guide.md) defines setup and trust prerequisites. APIs use an authenticated OIDC session; POST requires CSRF. They work without an organization membership. No bearer-client contract is introduced.

Machine-readable contract: [OpenAPI](platform-bootstrap.openapi.yaml).

## Read readiness

`GET /api/v1/platform/bootstrap`

Returns `200` with `{ "state": "READY" }` or `DISABLED`, `RECENT_MFA_REQUIRED`, `NOT_ELIGIBLE`, `EXPIRED`, `EXISTING_PLATFORM`, `CONSUMED`. Bootstrap flags and validated platform-role/recent configured MFA gate the restricted database read. Another identity's allowlist details are never returned. Database/role configuration failures return 503.

## Consume once

`POST /api/v1/platform/bootstrap`, `Content-Type: application/json`

```json
{ "commandKey": "7b8f03ea-58c9-44cf-a7d1-f0ba013cc17e" }
```

Only a single UUID `commandKey` is accepted. Unknown/duplicate fields, trailing JSON, missing key or input above 2048 characters are rejected with 422. The issuer, subject, token role, assurance and authentication time come from the server-validated principal. Client-supplied actor/tenant fields cannot select the operator.

Success is 201 for the first committed activation, 200 for a replay of that actor's same command. Body:

```json
{ "entitlementId": "d7f237f5-93a7-42d3-998b-8c68de1cf157", "replayed": false }
```

The fixed operation has no mutable business payload; UUID receipts are keyed by issuer/subject/command and record `PLATFORM_BOOTSTRAP`. This is not yet the general administrative command/idempotency contract for tenant/invitation commands. Same-key retry rechecks current application flags, MFA, live IAM role/account and active result entitlement; a revoked result is not replayed as successful authorization.

| Status | Meaning |
| --- | --- |
| 403 | Missing eligibility/recent MFA, wrong approved identity, revoked result or failed current account/role eligibility; CSRF failures also use the existing session recovery behavior. |
| 409 | Approval disabled/expired/already consumed, different new command after consumption, or an existing platform entitlement requires controlled recovery. |
| 422 | Invalid strict command body/form fields. |
| 503 | IAM preflight or restricted database/role unavailable. IAM failure happens before SQL submission; a later database failure may be uncertain, so retain the command key. |

Entitlement, receipt, approval consumption and administrative audit commit in one PostgreSQL transaction. No tenant, organization membership, financial authority or external IAM mutation is created. The HTML equivalents are GET/POST `/platform/setup`, with review, clear states and a same-key recovery form. Saved authenticated GETs may resume directly; saved POSTs never execute on login.
