# Controlled platform-administrator bootstrap

This increment activates the first approved platform entitlement through JustBAF's UI. It does not yet create tenants, invite users or grant business membership. Use an isolated qualification environment first; actual realm permissions, MFA, browser/accessibility and recovery acceptance remain required before a production rollout.

## Trust and prerequisites

The deployment/IAM operators establish the initial trust root. A JustBAF application user cannot approve themselves, edit the allowlist, obtain a control-plane credential or appoint another root through this feature. Existing configuration authors are not promoted. Issuer plus immutable subject identifies the operator; username and email do not substitute for it.

Keep Java 21, the existing Boot/dependency policy and Flowable 8.0.0. No main datasource, realm settings, secrets or dependency versions are changed by this increment.

## 1. Prepare database roles and schema

1. Back up and migrate through V9 using the existing migration identity. V1-V8 are unchanged. V9 creates bootstrap state, immutable administrative receipts/audit and two fixed functions. State starts DISABLED; PUBLIC cannot execute either function.
2. As the trusted database deployment administrator, review and execute [control-plane-role.sql](../justbaf-deployment/postgres/control-plane-role.sql). It is transactional and may be repeated. It installs narrowly privileged NOLOGIN function ownership and forced-RLS policies, fixes function search paths, and grants only the two EXECUTE permissions to `baf_control_executor`.
3. Through your secret-management process, create a separate LOGIN with NOSUPERUSER, NOCREATEDB, NOCREATEROLE, NOBYPASSRLS and no ownership/table grants, and grant it only `baf_control_executor`. Do not grant it `baf_runtime`, `baf_control_owner` or CREATE on public. Do not grant either control role to the ordinary runtime login. Supply the dedicated login through external configuration; passwords must not appear in command arguments, repository files or tickets.
4. Apply the existing runtime SELECT grants for administrative access discovery as appropriate. The ordinary runtime still has no administrative write policy or bootstrap EXECUTE grant. The production startup guard now rejects runtime logins that can assume either control-plane role.
5. The Java bootstrap connection additionally qualifies its effective role and privileges before use: no superuser/BYPASSRLS/role creation/database creation, owner membership, public CREATE, runtime-role membership or application-table access; both required function EXECUTE permissions must exist. A misconfigured credential fails closed. Provisioning functions run through the dedicated credential, never a forged business TenantScope or client-supplied GUC bypass.

The deployment script assumes a trusted DBA can create/transfer roles and functions. Never run it against a database selected only by assumption. It creates no login, password, tenant or entitlement.

## 2. Qualify the actual Keycloak client and administrator

1. In the existing realm, configure the JustBAF client role `justbaf-platform-admin` and approved operator/group assignment. Do not replace/import over an existing customer realm.
2. Configure the application client-role mapper as multivalued String claim `justbaf_roles`, included in the ID token. Restrict scope mappings and evaluate a real token. JustBAF maps this claim from the ID token, not user-info claims or email.
3. Configure the realm's administrative MFA flow and its assurance values. Verify password-only authentication cannot produce a value accepted as administrative MFA. `acr` is deployment-specific; JustBAF has no default accepted value. Verify the ID token also contains the real `auth_time`.
4. Create a dedicated confidential service client for backend eligibility reads, with client credentials. Qualify the least privileges necessary to read the selected user's enabled state and effective client-role mappings for the actual application client. Do not use realm-admin as a shortcut. The adapter does not create users, mutate roles or send mail in this increment.
5. Record the application's internal Keycloak **client UUID**, not its public `clientId`, in `application-client-uuid`. Verify the approved identity's immutable subject against the actual account and exact trusted issuer.
6. The adapter gets a service token, checks the account ID/enabled state, then the effective client role using the [official Admin REST endpoints](https://www.keycloak.org/docs-api/latest/rest-api/index.html). Redirects are not followed; provider bodies, bearer tokens and client secrets are not returned to users. Wrong issuer, removed role, disabled/deleted account deny activation; IAM/configuration/network errors fail closed with 503.

HTTPS is required. Explicit loopback HTTP is available only for disposable local qualification by setting `allow-loopback-http=true`; non-loopback HTTP is rejected. This server configuration is not tenant-editable. No live Keycloak configuration is changed automatically.

## 3. Configure the application without changing its normal connections

Copy [the example external configuration](../justbaf-deployment/config/administration-bootstrap.example.yml) to a protected location outside source control, and load it with `SPRING_CONFIG_ADDITIONAL_LOCATION`. Retain the normal datasource/OIDC configuration. Populate secret placeholders through the deployment's existing secret mechanism.

| Setting | Purpose |
| --- | --- |
| `justbaf.administration.enabled` | Enables administrative access discovery; default false. |
| `justbaf.administration.bootstrap.enabled` | Enables controlled bootstrap; default false. |
| `justbaf.administration.bootstrap.jdbc-url/username/password` | Separate restricted control-plane connection to the intended application database; no fallback to the business credential. Use the deployment's PostgreSQL TLS verification settings. |
| `justbaf.administration.bootstrap.accepted-acr` | Explicit collection of independently qualified administrative MFA values; empty configuration cannot enable bootstrap. |
| `justbaf.administration.bootstrap.max-authentication-age-seconds` | Default 300, allowed 30-900. Future, absent or expired authentication time is denied. |
| `justbaf.identity.admin.enabled` | Enables live Keycloak preflight; default false. Without it, activation fails closed. |
| `justbaf.identity.admin.issuer` | Exact trusted issuer, including realm; must match the operator's validated issuer. |
| `justbaf.identity.admin.client-id/client-secret` | Backend eligibility service-client credentials. |
| `justbaf.identity.admin.application-client-uuid` | Internal UUID of the application client whose effective platform role is checked. |

This dedicated datasource is held internally by bootstrap and is not registered as the business DataSource bean. Existing JPA, Flyway and Flowable connections remain selected by their normal configuration. Connection/IAM timeouts are bounded, and IAM calls occur before acquiring database locks.

## 4. Approve a short bootstrap window

After identity and MFA qualification, a trusted deployment DBA runs [approve-platform-bootstrap.sql](../justbaf-deployment/postgres/approve-platform-bootstrap.sql) using `psql` against the explicitly selected database. Pass non-secret variables `bootstrap_issuer`, `bootstrap_subject` and `bootstrap_approval` (the approved change/ticket reference), through psql `-v` parameters. Use existing secure connection credentials, not a password argument.

The script locks the singleton, rejects consumed setup or any existing platform entitlement, and approves precisely that identity for 15 minutes. Blank fields fail database constraints. An expired unconsumed approval can be reviewed/renewed through this deployment procedure; consumed setup cannot be reopened. This deployment approval is the initial bootstrap exception to ordinary independent administrative approval.

Enable the application flags for the approved window. The root login must be authenticated recently with the configured MFA and mapped platform role. A redeployment or application flag alone does not restore a consumed approval.

## 5. Activate through the UI

1. Open `/platform/setup`; unauthenticated users go through the normal OIDC login. A saved GET returns directly to setup without requiring business workspace selection. POST commands are never replayed by login routing.
2. Review the displayed readiness. Missing/recent-MFA, disabled, wrong-identity, expired and existing-platform states explain the appropriate action and do not expose another person's approval identity.
3. When READY, review the one-time privilege explanation and select **Confirm platform administrator activation**. CSRF and strict form/JSON fields are enforced. There is no actor/issuer field in the command.
4. JustBAF verifies current Keycloak eligibility before opening the database connection. The function takes the singleton lock, checks approval/expiry and existing entitlement, then commits entitlement, command receipt, attributable audit and consumed state together.
5. Success shows completion and a confirmation reference. Open `/administration` to see the active platform assignment. This does not create an organization workspace, give business-record visibility or grant release/financial approval.
6. Disable the bootstrap flag and retain immutable approval/receipt/audit evidence. Keep administrative discovery enabled only as approved for the environment. No tenant creation/invitation workflow is available yet.

## Recovery and support

- If IAM cannot establish current eligibility, no new command is submitted to the database. Correct IAM/service-client/configuration problems, then retry deliberately.
- A database/network error after submission can leave the outcome uncertain. The HTML recovery page retains the exact UUID command key and correct error status. Retry using that same key; a committed result replays without a second entitlement/audit. A new key after consumption conflicts. Do not automate blind retries or assume a 503 proves rollback.
- If the page is lost, inspect `/platform/setup` and `/administration`. CONSUMED plus active assignment confirms recorded setup; a deployment operator can inspect immutable receipts/audit through the approved database support procedure. No general administrative audit explorer is delivered yet.
- If an existing entitlement is revoked/lost, initial bootstrap refuses to mint another. A general independent recovery workflow remains pending. Do not reset the singleton, drop constraints/triggers, delete audit or recreate the realm as a workaround. Resolve through the approved deployment/security recovery process and record that missing recovery acceptance as a production gate.
- Turn bootstrap off to stop new activation attempts. Preserve V9 data on rollback; replay evidence and external identity references must survive deployments. V9 is additive and existing business execution remains compatible, as covered by regression tests. It does not call a remote IAM mutation, so no partial remote resource needs compensating here.

## Verification boundary

Automated tests cover claim/assurance gating, live-IAM HTTP paths/failure/redirection, strict API/form/CSRF behavior, post-login routing, real non-owner PostgreSQL EXECUTE boundaries, one-time concurrency, idempotent replay, transaction rollback and immutable consumption/evidence. All database tests use isolated containers; HTTP contract tests use a local mock provider. Real deployed Keycloak privileges/composite/group semantics and MFA, browser/accessibility testing, restore/recovery rehearsal and business acceptance remain separate required gates. See the implementation plan for the exact latest results.
