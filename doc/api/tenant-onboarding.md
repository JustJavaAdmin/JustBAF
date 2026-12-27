# Tenant onboarding and administration API

Session/CSRF APIs; configured recent MFA and live eligibility required for administrative calls. Actor issuer/subject/roles come only from validated OIDC. Quotas/activation/lifecycle are platform-only; other tenant commands require a live tenant assignment and its exact IAM group. Invitation acceptance is a separate authenticated identity-bound path.

- `GET /api/v1/administration/tenants/{id}/onboarding`: protected tenant/profile/quota/readiness, bounded collection previews, operation health/attempts and latest audit. Secrets/lease tokens/provider responses excluded.
- `GET .../{id}/directory?email=...`: bounded exact-email candidates; explicit selected subject required for an existing identity. No global directory enumeration or email-to-identity auto-merge.
- `GET .../{id}/records?collection=memberships&query=name&before={uuid}&limit=25`: 1-50 records, literal query at most 160 characters, UUID-descending keyset pages. Collections: memberships, invitations, administrators, access, approvals, operations, attempts, audit. Returns `records` and nullable `nextBefore`; preserve filters on continuation. All pages repeat current scope checks; no snapshot/export guarantee.
- `POST /api/v1/administration/tenants/{id}/commands`: strict JSON below, unknown outer/action fields, duplicate fields and trailing JSON rejected; bounded 15000 characters and scalar payload fields. Reason required, 1-1000 characters. Returns resource/tenant ID and new revision; replay returns stored result after current authorization.
- `GET /api/v1/onboarding/invitations`: only invitations bound to the authenticated issuer/subject; does not reveal another recipient's tenant.
- `POST /api/v1/onboarding/accept`: strict `{ "invitationId": "uuid", "commandKey": "uuid" }`. Requires current account enabled, exact verified invited email and completed required actions; administrator acceptance additionally requires fresh qualified MFA, refreshed tenant-admin token eligibility and current tenant-specific group membership.

```json
{
  "commandKey": "22704bd4-4656-4e6b-a2b8-82f74ed0da3e",
  "expectedRevision": 0,
  "action": "QUOTAS",
  "payload": { "organizations": 10, "memberships": 100, "administrators": 5, "reason": "Approved capacity profile" }
}
```

| Action | Additional payload fields beyond reason | Boundary |
| --- | --- | --- |
| QUOTAS | organizations, memberships, administrators | Platform; cannot shrink below active/reserved usage. |
| INITIAL_INVITE | optional selectedSubject | Platform + PROVISIONING; uses reviewed setup contact; controlled initial approval exception. |
| INVITE | organizationId, name, email, administrator, bundle, optional selectedSubject | Active tenant; reserves quota; admin/high privilege requires independent check. |
| APPROVE_INVITE / REVOKE_INVITE / RESEND_INVITE | invitationId | Independent checker for approval; no reuse/expiry bypass; resend is explicit and not proof of delivery. |
| ACTIVATE | none | Platform; accepted verified administrator, live IAM/group, active organization and configured quotas required. |
| CREATE_ORGANIZATION | code, name | Active tenant, unique code, quota. |
| ORGANIZATION_STATUS | organizationId, status ACTIVE/INACTIVE | Own tenant, capacity and live business access respected. |
| PROFILE | name, timeZone, currency | Own tenant; stable IDs/key unchanged. |
| REVOKE_MEMBERSHIP | membershipId | Own tenant; retires old access/financial grants; does not implicitly revoke independent admin assignment. |
| REVOKE_ADMINISTRATOR | assignmentId | Verified replacement/last-admin guard; local revoke before scoped IAM cleanup. |
| REQUEST_ACCESS | membershipId, bundle | Creates independent approval request. |
| APPROVE_ACCESS / REJECT_ACCESS | approvalId | Different authorized actor from maker. |
| REVOKE_ACCESS | assignmentId | Source-aware removal preserves other sources. |
| RETRY_OPERATION | operationId | Retryable/manual-review state only, explicit reason; potential email duplication acknowledged. |
| TENANT_STATUS | status SUSPENDED/ACTIVE | Platform, valid suspend/restore transition. |
| OFFBOARD | none | Platform; revoke locally, cancel invitations and queue owned-group cleanup; retain evidence. |
| ARCHIVE | retentionAcknowledged true | Platform + OFFBOARDING + completed cleanup, explicit retention/work acknowledgment. |

Bundles: REQUESTER (`service.initiate`), READER (`configuration.read`), AUTHOR (`configuration.read/write`), TESTER (`configuration.read`, `release.test`), RELEASE_APPROVER (`configuration.read`, `release.approve`), PUBLISHER (`configuration.read`, `release.publish`), AUTHORITY_MANAGER (`authority.manage`), AUDITOR (`audit.read`). Role names never become arbitrary capability strings. Existing financial/maker-checker enforcement is unchanged.

403 denies current identity/scope/independence; 404 hides unavailable scoped resources; 409 conflicts on revision/state/capacity/key; 422 rejects validation; 503 means provider/database outcome unavailable or uncertain. A 503 after SQL submission does not prove rollback. Preserve the same command identity/payload and inspect audit/state; never automatically submit a different command key.

HTML routes: `/administration/tenants/{id}/manage`, `/administration/tenants/{id}/records`, protected command/retry POSTs and `/onboarding` acceptance. `/administration/reauthenticate` accepts only allowlisted administrative GET destinations and preserves session drafts through fresh OIDC authentication without command replay.
