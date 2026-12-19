# Implemented direct authority contracts

The original API creation contract below remains compatible. Browser grant creation now uses durable scoped command receipts; searchable pages, member lookup and enriched change evidence are described in [the remediation contracts](ui-remediation-contracts.md). A fresh browser form represents a separate creation intention.

These session-authenticated endpoints use the selected membership in `HttpSession`, derive tenant/organization on the server and require live `authority.manage`. All mutations require the existing session CSRF token. No tenant or organization request field is accepted. JSON rejects unknown properties and trailing content.

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/authority/grants` | Up to 200 most recent scoped grants, including revoked records. |
| GET | `/api/v1/authority/members` | Up to 200 active members in the selected organization, excluding the manager. |
| POST | `/api/v1/authority/grants` | 201 and the created grant. Each successful request creates a separate record. |
| POST | `/api/v1/authority/grants/{id}/revocation` | 204 after revision-checked revocation. |

Grant body (substitute a member UUID from the authorized member list):

```json
{
  "membershipId": "00000000-0000-4000-8000-000000000001",
  "action": "expense.approve",
  "limitAmount": 25000.1234,
  "currency": "NGN",
  "validFrom": "2026-12-18T09:00:00Z",
  "validTo": null,
  "reason": "Assigned travel approval responsibility"
}
```

The amount must be positive, have at most 15 integer digits and four decimal places. Action matches `[a-z][a-z0-9_.-]{1,99}`; currency is three uppercase letters. `validFrom` is required; optional `validTo` must be later than both `validFrom` and the current instant. Effective intervals include the start and exclude the end. The reason must contain 1–1000 nonblank trimmed characters. Self-grants, foreign-organization members and inactive recipients are rejected. These grants confer workflow decision authority; they do not confer module permissions.

Revocation body:

```json
{"expectedRevision": 0, "reason": "Responsibility ended"}
```

Grant responses contain `id`, `membershipId`, `memberName`, `action`, `limitAmount`, `currency`, `validFrom`, `validTo`, `status` and `revision`. ACTIVE indicates stored state; a future, expired or inactive-holder grant is not currently usable. Grant creation/revocation reasons and actor/time metadata are persisted with the grant; the general audit event captures actor, resource, action, outcome and correlation. A public audit explorer is still pending.

Invalid commands return 422, missing authority returns 403, and an unavailable/foreign/already-revoked/stale grant revocation returns 409 without identifying another workspace's record. Browser management is at `/admin/authority`. Local Alice/Bruno have management permission; Helen/Fatima retain decision authority without management permission.

Revocation applies at the next guarded authority check. Other live grants remain effective. Existing tasks are not automatically reassigned; exceptions/reassignment operations, position/delegation rules, search/pagination and idempotent creation remain later work. See [ADR-003](../adr/ADR-003-direct-authority-administration.md).
