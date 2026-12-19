# Implemented business audit explorer

The read-only explorer is available at `/admin/audit` and `GET /api/v1/audit/events`. It uses the existing OIDC session and selected membership. Every database query requires live `audit.read` and enforces both tenant and organization on the server. Client tenant/organization parameters do not select scope. Local Alice and Bruno receive this permission; reviewers do not receive it automatically. Production permission provisioning remains explicit.

| Query parameter | Meaning |
| --- | --- |
| `action` | Exact action, up to 100 characters; blank means no filter. |
| `resourceId` | Exact resource identifier, up to 255 characters. |
| `actorId` | Recorded membership UUID. |
| `correlationId` | Correlation UUID. |
| `from` | Inclusive ISO-8601 instant, e.g. `2026-12-18T00:00:00Z`. |
| `until` | Exclusive ISO-8601 instant; must be later than `from`. |
| `limit` | Integer 1–100; default 25. |
| `cursor` | The previous response's opaque `nextCursor`, at most 256 characters. |

Example: `GET /api/v1/audit/events?action=AuthorityRevoked&limit=25`.

The response contains `events` and nullable `nextCursor`. Each event contains `id`, `occurredAt`, `actorId`, `actorName`, `action`, `resourceId`, `outcome` and `correlationId`. Form values, release artifacts, issuer/subject credentials and security-denial records are not part of this representation. Actor names are current directory labels, not historical snapshots; the recorded membership UUID is the permanent actor identifier. Unavailable directory entries display “Former or unavailable member”.

Results sort by recorded timestamp descending, then event UUID descending. Pagination uses both keys, retrieves at most `limit + 1` records and performs no unbounded count query. Pass the cursor with the same filters; clear it when starting a different search. The cursor is an unsigned pagination position, not an authorization token: all scope and permission checks still apply when it is changed or reused.

Pagination is a live feed, not a repeatable-read export or complete database snapshot. Newer events above the position do not repeat on an older page; late commits with older recorded timestamps can appear later. Recorded timestamps and UUID order do not establish a total causal ordering. Exports requiring a stable snapshot need a separate implementation.

Invalid filters/cursors return 422; insufficient live permission returns 403 for valid requests. Anonymous requests use the application's sign-in redirect. Browser filter errors preserve entered values and offer reset. Exact filters use bound SQL parameters; wildcard/full-text search is not implemented.

V6 adds scoped timestamp/UUID, action and correlation indexes. The runtime role gains SELECT on the existing forced-RLS audit table while its append-only trigger remains in force. Permission validation acquires the shared tenant guard, so revocation is serialized with a read. There is no audit update/delete endpoint.

Remaining work: stable exports, retention/legal holds, historical actor labels beyond existing workflow evidence, security incident/denial operations, full capture-coverage acceptance, operational access monitoring, and visual/manual accessibility/UAT qualification. This explorer does not complete the full M18 governance or security product.
