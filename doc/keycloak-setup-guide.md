# JustBAF: end-to-end Keycloak setup

Reviewed against the current application adapters and configuration on 19 December 2026. This is an operator setup guide, not confirmation that a deployed realm or production onboarding has passed acceptance. No live realm, database or secret was changed when preparing it.

Use this together with [tenant onboarding](tenant-onboarding-guide.md), [controlled platform bootstrap](administration-bootstrap-guide.md) and [the external configuration template](../justbaf-deployment/config/administration-bootstrap.example.yml). Older bootstrap/setup guides describe earlier increments; use the V11 onboarding prerequisites for the complete feature.

## 1. Record the environment before changing anything

Use the existing application realm. Do not import a replacement realm over it. Work in a disposable qualification realm before production.

| Record | Meaning / example |
| --- | --- |
| Keycloak origin | Public, trusted HTTPS origin, e.g. `https://identity.example.com` |
| Realm | Existing application realm, e.g. `ProcessManagement` |
| Issuer | Exact discovery issuer, e.g. `https://identity.example.com/realms/ProcessManagement` |
| Application base URL | Browser-visible JustBAF origin, e.g. `https://justbaf.example.com` |
| Browser client ID | Existing public identifier, e.g. `processManager`; local installations may use `justbaf-web` |
| Browser client UUID | Internal Keycloak ID for that client; different from client ID |
| Reader client ID | Recommended new name: `justbaf-iam-reader` |
| Provisioner client ID | Recommended new name: `justbaf-iam-provisioner` |
| Initial operator subject | Immutable Keycloak user ID of the independently approved first platform administrator |
| Qualified administrative ACR | Exact ID-token value proven to require MFA, e.g. `urn:justbaf:loa:2` |

Use one consistent set throughout. Browser callback, onboarding and logout URLs must use the actual public app origin. Native/local ports can differ: an app on `9090` needs that port in its URIs; an app on `19090` needs `19090`. Local Keycloak on `8081` is a separate origin. Do not combine a local realm's subjects with production identity bindings.

Open the issuer's `/.well-known/openid-configuration` endpoint and check its `issuer` exactly matches the configured value. Check DNS, TLS trust and reachability from the application host as well as the browser. Behind a proxy, configure Keycloak's supported public-hostname/proxy settings so discovery and action links advertise the correct external URL.

Keep an independent Keycloak operator session available while qualifying authentication changes. JustBAF platform administrators are application administrators; they do not need Keycloak Admin Console access.

## 2. Set realm account policy

In **Realm settings > Login**, review the existing realm policy with its owner:

- Enable login with email for a friendly login experience. Newly provisioned accounts have opaque usernames `justbaf-{operationUUID}`.
- Keep **Email as username** off for this provisioning adapter: it deliberately supplies an operation-based username separate from email.
- Disable duplicate emails for new deployments. Resolve existing duplicates explicitly before changing an established realm; the application will not merge identities by email.
- Keep public user registration off unless a separately approved registration journey is required. Signing up would not grant a JustBAF workspace anyway.
- Enable email verification and password recovery as approved, after SMTP works. Avoid end-user username changes that interfere with operation ownership reconciliation.
- Preserve existing federation/identity-provider settings. Federated or read-only accounts need separate qualification for email actions, MFA and profile updates.

In **Authentication > Required actions**, enable `Verify Email`, `Update Password` and `Configure OTP`. Enabling an action makes it available; it does not require setting every action as a realm-wide default. The application sets the required actions on newly created identities.

## 3. Configure the existing browser login client

Open **Clients > [existing JustBAF client]**. Create an OpenID Connect client only if one does not already exist.

| Setting | Value |
| --- | --- |
| Client authentication | On; this is a confidential server-side application |
| Standard flow | On |
| Implicit flow | Off |
| Direct access grants | Off unless an independently required integration uses them |
| Service accounts roles | Off for this browser client |
| Authorization services | Not needed for JustBAF application permissions |
| PKCE method | S256; the application preserves PKCE during administrative refresh |
| Valid redirect URI | `APP_BASE_URL/login/oauth2/code/keycloak` |
| Additional valid redirect URI | `APP_BASE_URL/onboarding` for action-email completion |
| Valid post-logout redirect URI | `APP_BASE_URL/` |
| Web origins | Exact approved origin if CORS is needed; no broad wildcard |

Replace `APP_BASE_URL` with the literal URL. Register exact production HTTPS URIs, including path and port. A normal sign-in callback is not the onboarding URL. Keep the browser client secret in the server's existing OIDC secret configuration; it is different from both backend service secrets.

Record the internal client UUID from the selected client's Admin Console URL (`.../clients/{UUID}/...`) or an exact `clientId` lookup through Admin REST. Never put the public client ID into `application-client-uuid`.

## 4. Create the two JustBAF client roles

Under **Clients > [browser client] > Roles**, create:

| Client role | Privilege / additional requirements |
| --- | --- |
| `justbaf-platform-admin` | Eligibility for platform administration; additionally requires a database platform entitlement, live IAM eligibility and recent qualified MFA. |
| `justbaf-tenant-admin` | Eligibility for assigned tenant administration; additionally requires a database tenant-admin assignment, membership of that tenant's stored Keycloak group and recent qualified MFA. |

Create these as roles of the browser client, not similarly named realm roles. Do not make them default roles. Do not grant either to every application user.

Business bundles such as REQUESTER, AUTHOR, PUBLISHER and AUDITOR are managed by JustBAF. Do not manufacture Keycloak roles for `service.initiate`, `release.publish` or other database permissions. Neither administrative role grants financial authority or removes independent approval requirements.

## 5. Add the mandatory ID-token role mapper

Under the browser client's **Client scopes**, open its dedicated scope, then **Mappers > Configure a new mapper > User Client Role**. Set:

| Field | Value |
| --- | --- |
| Name | `JustBAF application roles` |
| Client ID | Browser public client ID, e.g. `processManager` |
| Client role prefix | Empty |
| Multivalued | On |
| Token claim name | `justbaf_roles` |
| Claim JSON type | String |
| Add to ID token | On: mandatory |
| Add to access token | Optional, according to other consumers |
| Add to userinfo | Not a substitute for the ID-token claim |

Restrict role scope mappings to the approved application roles and turn **Full Scope Allowed** off. Retain other login scopes required by the application. Evaluate the client scopes for an approved user, then verify a fresh real login locally.

The application explicitly reads a collection named `justbaf_roles` from the **ID token**. A string, `realm_access`, `resource_access`, or userinfo-only mapping will not enable administration. An illustrative result is `"justbaf_roles": ["justbaf-platform-admin"]`; never paste actual tokens into public decoder websites or support tickets.

## 6. Establish the first platform operator

1. Create a human group such as `justbaf-platform-administrators`.
2. In its role mappings, assign the browser client's `justbaf-platform-admin` role.
3. Add only the independently approved first operator. Confirm the operator is enabled and has their own working email and MFA.
4. Record the operator's immutable user ID and exact issuer for the database bootstrap approval.
5. Log out and back in after role changes. Confirm the role appears in the ID-token array.

Group membership establishes IAM eligibility only. The one-time application bootstrap in section 12 establishes the platform entitlement. A Keycloak realm-admin account is not automatically a JustBAF administrator.

Do not manually pre-create all tenant administrator groups. The worker creates `justbaf-tenant-{tenantUUID}-admins`, marks it with `justbafTenant: [tenantUUID]`, maps only `justbaf-tenant-admin`, and stores the immutable group ID. Do not delete/recreate these groups or replace them with an arbitrary same-named group.

## 7. Create separate backend service clients

Create `justbaf-iam-reader` and `justbaf-iam-provisioner` as OpenID Connect clients in the same realm. On each:

1. Turn **Client authentication** and **Service accounts roles** on.
2. Turn Standard flow, Implicit flow and Direct access grants off. Browser redirect URIs are unnecessary for these clients.
3. Obtain its own secret from **Credentials** and store it through deployment secret management.
4. Under **Client scopes > Add client scope**, select the built-in **`kc-admin-api`** and add it as **Default**.
5. Turn Full Scope Allowed off; explicitly scope the approved roles through the dedicated scope's Scope/role mappings. Service-account assignments and token role scopes must agree.

Keycloak 26.8.2+ requires both the Admin API audience and the `kc-admin-api` scope. Its built-in scope supplies this. JustBAF currently requests client credentials without an optional `scope` parameter, so an optional-only assignment is insufficient. Apply the default scope to both backend clients. Do not disable the audience check to bypass a 401. [Official upgrade requirement](https://www.keycloak.org/docs/26.8.2/upgrading/).

### Reader permissions

In **Service account roles > Assign role > Filter by clients**, select only the necessary `realm-management` read/query roles. A qualification starting set is `view-users`, `query-users`, `query-groups`, and `view-clients`; evaluate composites and remove redundant permissions where supported.

Qualify that it can read a selected enabled account, exact-email directory results, current user groups and effective roles for the browser client's UUID. It must not create/update/delete accounts, send action emails, change membership or map roles. A shared realm may need fine-grained view permissions to restrict account visibility; the application's exact-email search does not itself limit what the credential could query directly.

### Provisioner permissions: production qualification

Use supported **Fine-Grained Admin Permissions v2** for the deployed version. In **Realm settings > Admin Permissions**, enable the supported permission model if not already enabled. Use **Permissions** to create policies for the provisioner's service-account identity and resource permissions for the following capabilities. Screen labels and available scopes must be checked against the installed version. [Official administration guide](https://www.keycloak.org/docs/26.8.0/server_admin/).

| Capability required by current adapter | Boundary to establish and prove |
| --- | --- |
| Create users and read/reconcile operation-owned users | Approved JustBAF namespace/ownership; no adoption by matching email |
| Read explicitly selected existing accounts | Only the approved selection/use case; no account reset or global deletion |
| Create/read tenant administrator groups | JustBAF-owned tenant groups and immutable ownership markers |
| Add/remove group memberships | Only those tenant groups; never the platform-operator group |
| Read browser client role definition | The intended application client |
| Map a role to a tenant group | Only `justbaf-tenant-admin`; never platform or realm management roles |
| Execute action email | Approved invitation accounts and required actions |

For each supported resource type, create the service-account policy, select the intended resources/scopes, attach the policy, then evaluate it and exercise actual Admin REST calls. Explicitly test denial against an unrelated tenant group, another client, the platform role, realm settings and global account deletion.

**Important qualification boundary:** a naming convention or application-side ownership check is not a Keycloak permission boundary. Do not assume the installed permission engine automatically recognizes `justbafOperation`, group-name prefixes, or future dynamically created groups. A static allowlist of today's group IDs does not authorize tomorrow's tenant group creation. Record how dynamic create permissions and subsequent resource restriction actually work. Where native permissions cannot express the required boundary, an independently restricted provisioning service or application/design change is required before production approval.

Broad `manage-users` is useful only as an explicitly approved compatibility profile in a disposable realm. Together with necessary query/client-view roles, it can help establish whether failures are permissions-related. It grants substantially wider authority and can bypass narrower controls; it is not a production least-privilege solution. Do not add `realm-admin`, `manage-realm`, `manage-clients`, or broad administrative composites as a shortcut.

## 8. Register the ownership attribute

Open **Realm settings > User profile > Create attribute**:

- Name: `justbafOperation` (case-sensitive).
- Multivalued: On.
- Required: Off; existing users need not have it.
- Permissions: administrators can view/edit; end users cannot view/edit.
- Do not add it as a user-editable onboarding field or login token claim.

The provisioner writes an operation UUID there and checks it after uncertain create responses. Verify a disposable created user's Admin REST representation preserves `attributes.justbafOperation` as an array. If it is dropped, account creation may succeed but reconciliation fails. Do not enable unrestricted unmanaged attributes to mask an incorrect schema. Keycloak user-profile permissions distinguish administrative and end-user access. [Official user-profile reference](https://github.com/keycloak/keycloak/blob/main/docs/documentation/server_admin/topics/users/user-profile.adoc).

### 8.1. Allow JustBAF to create accounts in a shared realm

1. Under **Groups**, create the top-level group `justbaf-managed-users`. Leave it empty, without subgroups or role mappings. Keep it out of the realm's default groups. Leave all current administrator and existing user memberships unchanged.
2. In **Permissions**, create a **Groups** permission named `justbaf-provisioner-managed-users`. Choose **Specific groups** and select only `/justbaf-managed-users`. Select **view**, **view-members**, **manage-members** and **manage-membership**. Attach the existing positive user policy for `service-account-justbaf-iam-provisioner` (for example, `justbaf-provisioner-policy`). Save.
3. Keep the provisioner's scoped query roles and separate tenant administrator permissions. Leave **Full Scope Allowed** off. Do not grant group **manage**, **manage-membership-of-members**, access to all groups or users, or realm-wide `manage-users`. **manage-members** permits changing and deleting accounts in the group. Restrict membership to accounts created through this workflow. See [Keycloak fine-grained admin permissions](https://www.keycloak.org/docs/latest/server_admin/#_fine_grain_permissions).
4. In **Realm settings > User profile**, confirm that `justbafOperation` from section 8 is always enabled. Leave it unset on existing accounts. Confirm that email login is enabled, duplicate emails are disabled and email as username is disabled.
5. Use the group's internal UUID for `KEYCLOAK_MANAGED_USERS_GROUP_ID`. Confirm the reader can inspect the group, role mappings, user profile and account memberships. Restart JustBAF with the setting. With this UUID configured, the worker checks the group path, ID, role mappings and ownership attribute before provisioning a new account. It verifies ownership and membership before requesting the setup email. A failed check stops provisioning without retrying creation outside the group.
6. Qualify in an isolated realm with a controlled inbox. Invite a new **REQUESTER**, verify that just one account is created on retry and confirm the account can verify its email and set a password. Check that creating an ungrouped account and accessing an unrelated account are denied to the writer. The group confers no JustBAF business permissions. Existing accounts still require explicit selection and retain their original group memberships.

Leaving the UUID unset preserves the legacy ungrouped creation request. In a shared realm, configure the UUID before inviting new accounts and keep ungrouped creation denied by Keycloak.

## 9. Configure and prove administrative MFA

Use a separate JustBAF browser authentication flow; retain the existing realm/master administrative flow. A simple deployment baseline is MFA for every user of the JustBAF browser client. An administrator-only conditional design needs separate qualification.

Under **Authentication > Flows**, create a dedicated browser flow using Keycloak's documented step-up pattern: an Alternative Cookie execution and an Alternative authentication subflow containing Conditional level-1 and level-2 subflows. Each level condition is Required; level 1 includes Required username/password and level 2 includes Required OTP. Configure LoA 1 as `1`, LoA 2 as `2`, and the level-2 maximum age as `300` seconds. Qualify the full flow, including existing-session behavior. [Official step-up flow procedure](https://www.keycloak.org/docs/26.5.7/server_admin/).

Map an explicit ACR such as `urn:justbaf:loa:2` to LoA `2`. On the JustBAF browser client, configure **Default ACR Values** and **Minimum ACR Value** to the qualified value, and select the custom flow under its browser authentication-flow override. Retain the `acr` mapper/default client scope so ID tokens report assurance. Default ACR alone does not enforce the minimum. [Official ACR settings](https://www.keycloak.org/docs/26.8.1/server_admin/).

JustBAF's administrative refresh requests `prompt=login` and `max_age=0`; it does not currently supply `acr_values`. The client minimum/default and qualified flow therefore matter. Configure `BOOTSTRAP_ACCEPTED_ACR` and `CONTROL_PLANE_ACCEPTED_ACR` to the exact qualified emitted value. Do not assume the literal value `2` proves MFA.

Verify with a new user, an existing SSO session, and a password-only attempt:

- Password plus OTP produces the accepted ID-token `acr` and a current numeric `auth_time`.
- Password-only authentication cannot authorize sensitive administration.
- After the application's 300-second administrative freshness window, refresh requires fresh authentication and the administrative action succeeds only afterward.
- Wrong, absent or stale assurance fails closed. Required-action OTP enrollment alone is not proof that later logins used MFA.

Keep server/device clocks synchronized. Review recovery-code/device-loss procedures with the IAM operator before rollout.

## 10. Configure email delivery

In **Realm settings > Email**, set the approved From address/display name, SMTP host, port, credentials and provider-required TLS mode. Use STARTTLS or implicit TLS as specified by the mail provider; do not enable settings blindly. Use a controlled inbox/SMTP sink for qualification. Test the connection with a valid administrator email, then send an actual required-action email to a disposable user.

Validate sender-domain authorization and delivery with the mail operator, including SPF/DKIM/DMARC where applicable. Ensure links use the public Keycloak hostname and return to the exact registered `APP_BASE_URL/onboarding` URL. Do not manually mark invitation recipients verified to avoid email qualification.

Current application behavior:

- New ordinary users require `VERIFY_EMAIL` and `UPDATE_PASSWORD`; new administrators additionally require `CONFIGURE_TOTP`.
- The action-email call explicitly sends `VERIFY_EMAIL`, plus `CONFIGURE_TOTP` for administrators. The new user's stored password required action must also complete.
- The request specifies the browser public client ID, the onboarding redirect and a lifespan of `604800` seconds (seven days). Application invitations also expire after seven days; a different policy needs application alignment.
- READY means Keycloak accepted the action-email request. It does not confirm mailbox delivery, reading or invitation acceptance. Review SMTP failures/bounces separately.

## 11. Connect the application to these clients

Copy [administration-bootstrap.example.yml](../justbaf-deployment/config/administration-bootstrap.example.yml) to a protected external location and load it with `SPRING_CONFIG_ADDITIONAL_LOCATION`. Keep normal datasource and browser OIDC configuration intact. Supply these environment values through your existing secret/configuration mechanism:

| Variable | Value / purpose |
| --- | --- |
| `KEYCLOAK_ADMIN_ISSUER` | Exact issuer used by the browser login |
| `KEYCLOAK_ADMIN_CLIENT_ID` | `justbaf-iam-reader` |
| `KEYCLOAK_ADMIN_CLIENT_SECRET` | Reader's private secret |
| `KEYCLOAK_PROVISIONING_CLIENT_ID` | `justbaf-iam-provisioner` |
| `KEYCLOAK_PROVISIONING_CLIENT_SECRET` | Provisioner's different private secret |
| `KEYCLOAK_MANAGED_USERS_GROUP_ID` | Internal UUID of the role-free group `/justbaf-managed-users` for scoped account creation (section 8.1) |
| `KEYCLOAK_APPLICATION_CLIENT_UUID` | Internal UUID of browser client |
| `KEYCLOAK_APPLICATION_CLIENT_ID` | Public browser client ID, e.g. `processManager` |
| `JUSTBAF_ONBOARDING_REDIRECT_URI` | Exact `APP_BASE_URL/onboarding` |
| `BOOTSTRAP_ACCEPTED_ACR` | Qualified MFA assurance value for initial root activation |
| `CONTROL_PLANE_ACCEPTED_ACR` | Qualified MFA assurance value for administration |

Flags in the template: `JUSTBAF_ADMINISTRATION_ENABLED`, `JUSTBAF_CONTROL_PLANE_ENABLED`, `JUSTBAF_IAM_PREFLIGHT_ENABLED`, `JUSTBAF_IAM_PROVISIONING_ENABLED`, `JUSTBAF_INVITATIONS_ENABLED`, and `JUSTBAF_IDENTITY_WORKER_ENABLED`. Enable them only in the prepared environment after qualification. `JUSTBAF_BOOTSTRAP_ENABLED` is temporary for the first-root window.

Also supply the separate `BOOTSTRAP_CONTROL_DB_*`, `CONTROL_PLANE_DB_*` and `IDENTITY_WORKER_DB_*` credentials shown in the template. They are database logins, not Keycloak credentials. Defaults intentionally disable administration/provisioning. An IDE does not automatically load `.env`; use its run-configuration environment or the documented local launcher.

Both IAM connections require HTTPS. Only disposable loopback development may set `justbaf.identity.admin.allow-loopback-http` and `justbaf.identity.provisioner.allow-loopback-http` true. Do not weaken production TLS trust.

## 12. Complete the database trust root and first tenant

Keycloak setup alone cannot create an active workspace. The application deployment operator/DBA must complete these steps:

1. Back up and apply additive migrations through V11 using the approved migration identity. Review the migration's existing-record/backfill privileges; use the deployment DBA where required. Keep the ordinary application runtime non-owner and without superuser/BYPASSRLS.
2. Apply reviewed role/function scripts in order: [control plane](../justbaf-deployment/postgres/control-plane-role.sql), [tenant provisioning](../justbaf-deployment/postgres/tenant-provisioning-role.sql), then [onboarding](../justbaf-deployment/postgres/onboarding-role.sql). Apply applicable runtime SELECT grants without blindly rerunning first-install role creation.
3. Provide separate restricted control and worker database logins as described in the onboarding guide. The control login inherits only `baf_control_executor`; the worker login only `baf_identity_worker`. Neither is the business runtime or function owner.
4. If no platform entitlement exists, have the approved DBA run [approve-platform-bootstrap.sql](../justbaf-deployment/postgres/approve-platform-bootstrap.sql) for the exact operator issuer/subject and approval reference. It creates a 15-minute window. Use secure existing database authentication, not a password in command arguments.
5. Temporarily enable bootstrap, sign in with the approved role and fresh MFA, open `/platform/setup`, and confirm activation. Disable bootstrap afterward. Do not reset consumed bootstrap state. If an active platform entitlement already exists, skip first-root bootstrap.
6. Open `/platform/tenants`, create/review the tenant setup, then open **Manage onboarding, capacity and access**. Save quotas explicitly; defaults alone are unconfirmed.
7. Start initial administrator onboarding. For an existing account, search its exact email and explicitly select the correct identity. Otherwise permit creation of an operation-owned account. Do not manually substitute a same-email subject.
8. Let the worker provision the owned group/account and request the email. Review operation state and attempts; resolve errors rather than treating PENDING or RETRY_WAIT as success.
9. The recipient completes email verification, password setup and OTP, returns to `/onboarding`, refreshes login/MFA if necessary, and accepts the invitation.
10. As platform operator, activate the verified tenant. An accepted administrator invitation alone leaves the tenant PROVISIONING. Activation enables workspace selection for the approved membership.
11. The assigned tenant administrator uses JustBAF to manage organizations, staff invitations and access. Later administrator/high-privilege appointments require the independent checker required by the application. Keep two approved administrators for handover testing.

Invitation acceptance binds exact issuer/subject, the current verified invited email and completed required actions. Administrator acceptance also checks current tenant-group eligibility and fresh MFA. A forwarded invitation URL does not grant its recipient authority. A role or group assignment alone never creates a tenant assignment.

## 13. Qualification checklist and troubleshooting

Capture redacted configuration, versions, operation/audit references and outcomes. Never record credentials, action links or full tokens in evidence.

| Check / symptom | Expected result / investigation |
| --- | --- |
| Backend token request | Each client independently obtains a service token; secrets and clients are not crossed. |
| Admin REST 401; expected audience missing | Check default `kc-admin-api`, issued scope and Admin REST audience, public hostname and correct realm. `realm-management` audience alone is insufficient. |
| Admin REST 403 | Check effective service-account permissions, role scopes and fine-grained policies. Do not respond by granting realm-admin. |
| Role exists but administration unavailable | Check browser-client role location, ID-token `justbaf_roles` array, fresh login, live account, MFA and database assignment. |
| No active workspace | Expected before verified membership and ACTIVE tenant/organization; use platform bootstrap/onboarding, not fabricated workspace rows. |
| Account exists but worker cannot reconcile | Verify exact operation username and admin-only multivalued ownership attribute; do not delete/adopt a shared account. |
| Invalid redirect / action email rejected | Check browser public client ID, exact onboarding URI registration, required actions, SMTP and writer permissions. |
| Email action succeeds but no invitation appears | Check bound issuer/subject, invited verified address, expiry and worker checkpoint; the email action itself is not business acceptance. |
| MFA repeatedly rejected | Check actual `acr`, `auth_time`, accepted-ACR configuration, flow override, client minimum and synchronized clocks. |
| Second tenant's administrator | Must not administer the first tenant or see its business records. |
| Shared identity removal | Removing one tenant's admin access must retain other tenant groups and the global account. |
| Reader negative tests | Account writes, role mappings, memberships and email calls denied. |
| Writer negative tests | Unrelated groups/clients, platform-role mapping, realm security and global account deletion denied. |
| Replay/recovery | Same-key retries preserve one outcome; uncertain email requests require explicit review before resend. |

Run the documented automated suites in an isolated environment, then complete real Keycloak, SMTP, MFA, browser and two-tenant UAT. A scope/permission change is qualified only after the actual adapter calls and negative tests pass.

## 14. Operating boundary and remaining acceptance

Restrict Admin Console access to IAM operators. Rotate reader and writer secrets separately; verify both after rotation. Retain approved realm configuration exports without secrets, protect database/identity backups, enable reviewed Keycloak event retention, and monitor worker errors/backlog and mail failures. Restores must preserve issuer, user/client/group UUIDs and application identity bindings.

This guide does not close the outstanding implementation/recovery acceptance in the tenant administration review. In particular, invitation revocation/re-invitation behavior, cancellation after remote group mutation, reconciliation under sustained backlog, and correction of initial-admin contact details require application-level verification and any necessary fixes. Keycloak settings alone cannot repair those behaviors. Do not infer production sign-off from a successful login or a delivered email; retain the required security, recovery and business acceptance gates.
