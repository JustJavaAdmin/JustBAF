# Deploy JustBAF to Contabo through Coolify

Use the existing Coolify installation to serve **[https://justbaf.justjava.tech](https://justbaf.justjava.tech)**. Keep the existing Keycloak realm and move a complete copy of the Windows PostgreSQL database to a private PostgreSQL resource on the VPS. This preserves JustJava, its administrator assignments, employees, invitations, audit history and expense process draft.

| Component | Production setting |
|---|---|
| Coolify project and environment | `JustBAF` → `Production` |
| Application domain | `https://justbaf.justjava.tech` |
| Routing | Browser HTTPS 443 → Coolify proxy → JustBAF HTTP 9090 |
| Application | Java 21, Spring profile `prod`, one replica initially |
| PostgreSQL | Version 18, database `justbaf`, internal port `5432` |
| Keycloak issuer | `https://ngcloak.justjava.tech/realms/ProcessManagement` |
| Realm and web client | `ProcessManagement` → `processManager` |

| Phase | Steps | Completion check |
|---|---|---|
| Prepare | [1. DNS](#1-check-the-existing-server-and-set-up-dns) · [2. Release](#2-prepare-the-release-on-windows) · [3. Keycloak](#3-prepare-the-existing-keycloak-client) | The reviewed release is on GitHub and Keycloak accepts the production URLs. |
| Move the data | [4. Database](#4-create-private-postgresql-18-in-coolify) · [5. Export](#5-export-and-transfer-the-existing-database) · [6. Restore](#6-restore-and-provision-restricted-database-users) | The restored database matches the source and the three restricted logins are ready. |
| Deploy | [7. Application](#7-connect-the-application-to-coolify) · [8. Settings](#8-set-runtime-variables-and-health-checks) · [9. Verification](#9-deploy-and-verify) | Existing users can sign in, reach the correct workspace and sign out. |
| Go live | [10. Onboarding](#10-enable-onboarding-and-hand-over-production) · [Rollback](#rollback-and-troubleshooting) | Only the production worker is active and a recoverable backup exists. |

**Keep the original database intact.** Inside a container, `localhost` refers to that container. The current Windows connection `localhost:5432/justbaf` will not reach the workstation from Contabo. If you intend to keep using the same running Windows database, skip the export and restore. First provide a reliable private network connection with verified TLS, backups and the restricted roles described in step 6. Do not publish PostgreSQL on the internet or run the first-restore commands on that instance.

## Before you start

- Have access to Coolify, DNS for `justjava.tech`, the GitHub repository, the existing Keycloak client, the source database and an SSH account with Docker access on the VPS. In the commands, replace `deploy@VPS_IP` with that SSH login. Verify the server's SSH host fingerprint through a trusted channel.
- Use **PowerShell on Windows** for repository and export commands, **Bash over SSH** for VPS commands and **psql** for the password prompts. Run commands in order. Stop and investigate a failed check before continuing.
- The reference snapshot on 27 December 2026 used PostgreSQL 18.4, Flyway V11 and Flowable 8.0.0.0. It had three active JustJava memberships, one active platform administrator and one **Configured expense approval** draft. Compare against the source again at transfer time. This guide assumes the V11 schema and role layout checked below.
- Rehearse the database restore on an isolated, disposable PostgreSQL 18 resource first. Use a separate empty resource for the final move. A database-only rehearsal needs no public hostname, application worker or live invitations. Only the production application should claim `justbaf.justjava.tech`.
- Schedule a maintenance window for the final transfer. Keep the old application and worker stopped after the final export. Keep the new worker off until verification. Never allow both database copies to process requests against the same live realm.

## 1. Check the existing server and set up DNS

1. Open **Coolify → Servers** and select the Contabo VPS. If Coolify is installed on this VPS, the server may be named **localhost**. Verify the server connection, available disk and memory, and running proxy. Leave the existing Coolify installation in place.
2. Open **Projects → New Project**. Enter **JustBAF**, optionally add **JustJava Business Automation Framework** as the description, and select **Create**. If the project exists, open it. Select **Production**. Use the same server and destination network for the production application and database.
3. At the DNS provider for `justjava.tech`, check for conflicting records at `justbaf`. Create or update the application record below. Leave `ngcloak.justjava.tech` and the Coolify dashboard records unchanged.

| Type | Name in the `justjava.tech` zone | Value |
|---|---|---|
| A | `justbaf` | Contabo VPS public IPv4 address |
| AAAA, optional | `justbaf` | VPS IPv6 address, only if the proxy works over IPv6 |

4. Verify resolution from Windows. The A record should return the intended public address if using DNS-only routing. An empty AAAA answer is expected for an IPv4-only setup.

```powershell
Resolve-DnsName justbaf.justjava.tech -Type A
Resolve-DnsName justbaf.justjava.tech -Type AAAA
```

5. Preserve working SSH and dashboard access. Allow inbound TCP 80 and 443 to the proxy. Leave 9090 and 5432 private. Check both the [Contabo firewall](https://docs.contabo.com/docs/network-services/firewall/) and the host firewall before changing rules. Review [Coolify domain routing](https://coolify.io/docs/core/networking/domains) if another service already claims the hostname.

## 2. Prepare the release on Windows

Use a reviewed checkout that includes the onboarding controller, V11 migration, sign-out fix and [administration configuration template](../justbaf-deployment/config/administration-bootstrap.example.yml). These are present in commit `d39e782`. The repository's [compose.yaml](../compose.yaml) starts local demonstration services. Keep it out of the production deployment.

### 2.1 Remove embedded credentials

1. Review local changes before creating the release branch. If the branch already exists, switch to it after saving unrelated work.

```powershell
Set-Location C:\workspace\JustBAF
git status --short --branch
git switch -c deploy/contabo
```

2. In [application.yml](../src/main/resources/application.yml), edit only the two values below, retaining their existing YAML indentation. Leave [application-prod.yml](../src/main/resources/application-prod.yml) in place.

| Existing property | Exact replacement value |
|---|---|
| `spring.datasource.password` | `${JDBC_DATABASE_PASSWORD}` |
| `spring.security.oauth2.client.registration.keycloak.client-secret` | `${KEYCLOAK_CLIENT_SECRET}` |

3. Supply these values privately in the local IntelliJ run configuration before the next local start. Rotate any real credentials previously committed. Coordinate the web client secret rotation with every application that shares `processManager`. Removing defaults from a new commit leaves older Git history intact. Keep the new secrets out of Git, build arguments, terminal history and screenshots.

### 2.2 Add the Docker build files

Save this as `Dockerfile` at the repository root, beside `pom.xml`. If a build file already exists, review and merge the changes. The build checks for the two placeholders, compiles the project with Java 21 and packages the existing frontend assets. The separate administration template supplies the configuration keys for the control plane and identity worker. Keep only placeholders in that template.

```dockerfile
# Put this file and .dockerignore at the JustBAF repository root for a Git deployment.
FROM maven:3-eclipse-temurin-21-noble AS build
WORKDIR /build
COPY pom.xml ./
COPY src/main/ ./src/main/
# Do not ship the repository's original development credentials in the JAR.
RUN grep -Fq '${JDBC_DATABASE_PASSWORD}' src/main/resources/application.yml \
 && grep -Fq '${KEYCLOAK_CLIENT_SECRET}' src/main/resources/application.yml \
 && ! grep -Eq '\$\{(JDBC_DATABASE_PASSWORD|KEYCLOAK_CLIENT_SECRET):' src/main/resources/application.yml \
 && mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-noble
RUN apt-get update && apt-get install -y --no-install-recommends curl ca-certificates \
 && apt-get clean && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /build/target/JustBAF-*.jar /app/justbaf.jar
COPY justbaf-deployment/config/administration-bootstrap.example.yml /app/config/administration.yml
ENV SPRING_PROFILES_ACTIVE=prod \
    SPRING_CONFIG_ADDITIONAL_LOCATION=file:/app/config/administration.yml
USER 10001:10001
EXPOSE 9090
ENTRYPOINT ["java","-jar","/app/justbaf.jar"]
```

Save the following as `.dockerignore` in the same directory.

```dockerignore
**
!Dockerfile
!.dockerignore
!pom.xml
!src/
!src/main/
!src/main/**
!justbaf-deployment/
!justbaf-deployment/config/
!justbaf-deployment/config/administration-bootstrap.example.yml
**/.env*
**/.local/
**/*.log
**/*.dump
**/*.backup
**/*.key
**/*.pem
**/*.p12
**/*.jks
```

### 2.3 Test and push the reviewed release

Run the tests before building the image. The Dockerfile skips tests during its packaging stage. The PostgreSQL integration suite needs a working Docker engine and uses isolated test resources. If local Docker is unavailable, run those checks in a Docker-enabled CI environment before production.

```powershell
mvn -B -ntp test
if ($LASTEXITCODE -ne 0) { throw 'Unit tests failed' }
mvn -B -ntp -Ppostgres-it verify
if ($LASTEXITCODE -ne 0) { throw 'Integration checks failed' }
docker build -t justbaf:contabo-check .
if ($LASTEXITCODE -ne 0) { throw 'Image build failed' }
```

Review the base images and pin approved digests for reproducible production releases. Check the intended private GitHub remote, branch and any automatic deployments. Stage only reviewed files. Exclude `.env`, `config/.local`, `.local`, logs, backups and build output. Review the staged contents privately because deleted lines can still reveal previous credentials.

```powershell
git add -- Dockerfile .dockerignore src/main/resources/application.yml
git diff --cached --stat
git commit -m "Prepare JustBAF for Coolify and require runtime credentials"
git push -u origin deploy/contabo
git rev-parse HEAD
```

Record the release commit ID and confirm that GitHub shows it on `deploy/contabo`. Use that branch in Coolify. All commands below use files in this guide or in the repository.

## 3. Prepare the existing Keycloak client

1. Open **Keycloak Admin Console → ProcessManagement → Clients → processManager → Settings**. Keep the realm, issuer, client UUID, user subjects, client role mappings and managed groups intact. JustBAF identifies a person by issuer and subject. Creating a different account with the same email does not restore their access.
2. Add these exact entries to the existing lists. Keep approved redirects required by other clients or by the local rollback plan. Avoid wildcards. Save the changes.

| Keycloak setting | Value to add |
|---|---|
| Valid redirect URIs | `https://justbaf.justjava.tech/login/oauth2/code/keycloak` |
| Valid redirect URIs, second entry | `https://justbaf.justjava.tech/onboarding` |
| Valid post logout redirect URIs | `https://justbaf.justjava.tech/` |

3. Confirm the existing `justbaf_roles` mapper, administrative MFA, SMTP and managed-users group. Record the actual verified MFA assurance value, the web client's internal UUID, the managed group UUID, and the separate reader and provisioning service client details in your secret manager. Preserve the existing permissions of the two service clients.
4. Verify the VPS can reach the realm. Run this over SSH. The returned issuer must exactly match the issuer in the table at the top of this guide. Check that the HTTPS certificate is trusted and the discovery document includes the logout endpoint.

```bash
curl -fsS https://ngcloak.justjava.tech/realms/ProcessManagement/.well-known/openid-configuration
```

For role mappings, invitation settings and MFA, see the [JustBAF Keycloak setup guide](keycloak-setup-guide.md) and [Keycloak administration guide](https://www.keycloak.org/docs/latest/server_admin/index.html).

## 4. Create private PostgreSQL 18 in Coolify

1. Open **JustBAF → Production → New Resource → Database → PostgreSQL**. For the rehearsal use a separate environment or clearly labelled disposable resource. Give the final database a distinct name such as `justbaf-postgres-prod`.
2. Before first start, select a patched PostgreSQL **18** image, set **Username** to `postgres`, choose a strong administrator password and set **Initial database** to `justbaf`. Use a dedicated resource with an empty database. Keep the public port disabled.
3. Confirm persistent storage at `/var/lib/postgresql` for PostgreSQL 18. Start the database and wait for it to become healthy. Record its resource UUID and the hostname from **General → Internal URL**. The application only needs the hostname from that URL. The URL can also contain the administrator's credentials.
4. Set up scheduled, encrypted off-server backups. Preserve role definitions, role memberships and credential recovery procedures separately. A single database dump omits cluster roles. Verify recovery on an isolated resource. See [Coolify PostgreSQL](https://coolify.io/docs/databases/postgresql) and [Coolify backups](https://coolify.io/docs/databases/backups).

**Checkpoint.** The application and database will share a private destination network. The application will connect to `jdbc:postgresql://<internal-postgres-host>:5432/justbaf` using three restricted logins. Reserve `postgres` for the database administrator.

## 5. Export and transfer the existing database

For the final move, pause new requests, let ongoing operations finish and stop the source JustBAF application in IntelliJ. This also stops its scheduled identity worker. Stop any other writers. **Keep the Windows PostgreSQL service running** to take the backup.

### 5.1 Record the source state

In PowerShell, use the PostgreSQL 18 tools explicitly. The workstation's default `pg_dump` was version 17.2, which cannot dump an 18.4 server. The source administrator must be able to read all rows, including those protected by row-level security. Run the following from the release checkout. Keep this PowerShell session open for the transfer.

```powershell
Set-Location C:\workspace\JustBAF
$pg = 'C:\Program Files\PostgreSQL\18\bin'
& "$pg\pg_dump.exe" --version
& "$pg\psql.exe" -X -h localhost -p 5432 -U postgres -W -d justbaf -v ON_ERROR_STOP=1
```

In **psql** run these read-only checks. Retain the results privately for comparison after the restore.

```sql
BEGIN READ ONLY;
SELECT current_database(), current_setting('server_version');
SELECT version, success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 3;
SELECT name_, value_ FROM act_ge_property WHERE name_ = 'schema.version';
SELECT t.tenant_key, t.status, count(m.id) AS active_memberships
FROM baf_tenant t LEFT JOIN baf_membership m
  ON m.tenant_id = t.id AND m.status = 'ACTIVE'
WHERE t.tenant_key = 'justjava' GROUP BY t.tenant_key, t.status;
SELECT count(*) AS platform_admins FROM baf_platform_entitlement WHERE status = 'ACTIVE';
SELECT d.title, d.state FROM baf_package_draft d JOIN baf_tenant t ON t.id = d.tenant_id
WHERE t.tenant_key = 'justjava' AND d.package_key = 'configured-expense';
SELECT state, count(*) FROM baf_identity_operation GROUP BY state;
SELECT rolname, rolcanlogin, rolsuper, rolbypassrls FROM pg_roles
WHERE rolname IN ('baf_control_owner','baf_control_executor','baf_identity_worker','baf_runtime');
SELECT DISTINCT tableowner FROM pg_tables WHERE schemaname = 'public';
SELECT count(*) AS control_functions FROM pg_proc WHERE pronamespace = 'public'::regnamespace
  AND prosecdef AND proowner = 'baf_control_owner'::regrole;
COMMIT;
\q
```

At the reference snapshot the latest successful migration was V11. The public tables belonged to `postgres`. There were 20 security-definer functions owned by `baf_control_owner`. The first three roles in the query were non-login roles and `baf_runtime` was absent. If this differs, have the DBA adapt the role and migration steps before restoring. Review pending or uncertain invitation work before cutover to prevent duplicate emails.

### 5.2 Take the backup and verify the transfer

Use a private, encrypted location outside the repository. Adjust the parent directory below if your Windows profile is not on encrypted storage. This command creates a unique transfer folder for each attempt. Use the same folder name on the VPS.

```powershell
$remote = 'deploy@VPS_IP'
$folder = 'justbaf-move-' + (Get-Date -Format 'yyyyMMdd-HHmmss')
$move = Join-Path $env:USERPROFILE $folder
New-Item -ItemType Directory -Path $move -ErrorAction Stop | Out-Null
$archive = Join-Path $move 'justbaf.dump'
& "$pg\pg_dump.exe" -h localhost -p 5432 -U postgres -W -d justbaf -Fc -f $archive
if ($LASTEXITCODE -ne 0) { throw 'Backup failed' }
& "$pg\pg_restore.exe" --list $archive | Select-Object -Last 5
if ($LASTEXITCODE -ne 0) { throw 'The backup catalogue could not be read' }
$hash = (Get-FileHash -Algorithm SHA256 -LiteralPath $archive).Hash
$grantFile = (Resolve-Path '.\justbaf-deployment\postgres\runtime-role.sql').Path
ssh $remote "umask 077 && mkdir '$folder'"
if ($LASTEXITCODE -ne 0) { throw 'Could not create the private transfer folder' }
scp $archive $grantFile "${remote}:$folder/"
if ($LASTEXITCODE -ne 0) { throw 'Transfer failed' }
Write-Output "VPS directory: $folder"
Write-Output "Expected SHA256: $hash"
ssh $remote
```

The backup contains employee data. Keep it out of Git, chat and support tickets. A readable catalogue and matching digest confirm transfer integrity. A full restore verifies recoverability. See [PostgreSQL pg_dump](https://www.postgresql.org/docs/18/app-pgdump.html) and [cluster roles and other global objects](https://www.postgresql.org/docs/18/app-pg-dumpall.html).

## 6. Restore and provision restricted database users

**Run this section only on a new, dedicated JustBAF database resource. Never target the source, Coolify's own database or a populated PostgreSQL resource.** The commands assume local administrative access via the database container's Unix socket. If authentication is required, use a protected PostgreSQL password file or your approved credential manager. Keep passwords out of commands and command history.

### 6.1 Identify the target in the VPS shell

Replace the folder name and container name with the values from your transfer and Coolify resource. Use the container name from `docker ps`, matching it to the resource UUID. Keep the same Bash session through step 6.

```bash
cd "$HOME/REPLACE_WITH_TRANSFER_FOLDER"
sha256sum justbaf.dump
docker ps --format 'table {{.Names}}\t{{.Image}}\t{{.Status}}'
DB='REPLACE_WITH_JUSTBAF_POSTGRES_CONTAINER'
docker exec "$DB" psql -X -U postgres -d justbaf -c 'SELECT current_database(), current_user, version()'
docker exec "$DB" psql -X -U postgres -d justbaf -c '\dt public.*'
```

Compare the full SHA-256 digest against the PowerShell output, ignoring letter case. Stop if it differs. Confirm the target is PostgreSQL 18, database `justbaf`, user `postgres` and has no public tables. Use UTF-8. A logical restore avoids copying Windows database files to Linux. Check sorting and case handling if the destination locale differs.

### 6.2 Prepare the three roles required by the archive

Run this entire block in Bash. The quoted delimiter prevents the shell from expanding PostgreSQL dollar quotes. These roles let PostgreSQL restore the original ownership and policies. The archive restores the existing administrative grants. Do not re-run the initial platform bootstrap.

```bash
docker exec -i "$DB" psql -X -U postgres -d justbaf -v ON_ERROR_STOP=1 <<'SQL'
BEGIN;
DO $$
BEGIN
  IF current_database() <> 'justbaf' OR current_user <> 'postgres'
     OR current_setting('server_version_num')::int / 10000 <> 18
     OR EXISTS (SELECT 1 FROM pg_tables WHERE schemaname = 'public')
     OR EXISTS (SELECT 1 FROM pg_roles WHERE rolname IN
           ('baf_runtime','baf_control_owner','baf_control_executor','baf_identity_worker',
            'justbaf_app','justbaf_control','justbaf_worker')) THEN
    RAISE EXCEPTION 'Expected a new, dedicated PostgreSQL 18 server with an empty justbaf DB. Stop and verify the target.';
  END IF;
END $$;
CREATE ROLE baf_control_owner NOLOGIN NOINHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE baf_control_executor NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE baf_identity_worker NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
COMMIT;
SQL
```

### 6.3 Restore the complete archive

```bash
docker exec -i "$DB" pg_restore -U postgres -d justbaf --exit-on-error --single-transaction < justbaf.dump
```

Wait for a successful exit before continuing. Preserve ownership, access grants, policies, Flyway history and Flowable tables. Avoid `--clean`, `--no-owner` and `--no-acl`. If restoration fails, inspect the first error and reconcile missing roles or other dependencies. The role creation in step 6.2 is a separate transaction. Do not blindly repeat it. See [PostgreSQL pg_restore](https://www.postgresql.org/docs/18/app-pgrestore.html).

### 6.4 Create application logins

Use the reviewed [runtime-role.sql](../justbaf-deployment/postgres/runtime-role.sql) from the same release. The block adds the two Flowable batch tables and two sequences observed in the source. It expects the original role layout and an absent `baf_runtime`. For a subsequent production restore, recover all existing roles first and use that backup's role inventory.

```bash
docker cp runtime-role.sql "$DB":/tmp/justbaf-runtime-role.sql
docker exec -i "$DB" psql -X -U postgres -d justbaf -v ON_ERROR_STOP=1 <<'SQL'
BEGIN;
DO $$
BEGIN
  IF current_database() <> 'justbaf' OR current_user <> 'postgres'
    OR current_setting('server_version_num')::int / 10000 <> 18
    OR EXISTS (SELECT FROM pg_roles WHERE rolname IN ('justbaf_bootstrap','justbaf_identity_worker'))
    OR NOT EXISTS (SELECT FROM public.flyway_schema_history WHERE version='11' AND success)
    OR NOT EXISTS (SELECT FROM public.act_ge_property WHERE name_='schema.version' AND value_ LIKE '8.0.0%')
    OR NOT EXISTS (SELECT FROM public.baf_tenant WHERE tenant_key='justjava' AND status='ACTIVE')
    OR NOT EXISTS (SELECT FROM pg_proc WHERE pronamespace='public'::regnamespace
         AND proname='baf_onboarding_command' AND prosecdef AND proowner='baf_control_owner'::regrole)
    OR EXISTS (SELECT FROM pg_roles WHERE rolname IN ('baf_runtime','justbaf_app','justbaf_control','justbaf_worker')) THEN
    RAISE EXCEPTION 'The target does not match the expected first restore of JustJava. Check owners, roles and history.';
  END IF;
END $$;
\i /tmp/justbaf-runtime-role.sql
-- The local Flowable 8 installation also has two FLW tables and two ACT sequences.
GRANT SELECT,INSERT,UPDATE,DELETE ON public.flw_ru_batch,public.flw_ru_batch_part TO baf_runtime;
GRANT USAGE,SELECT ON SEQUENCE public.act_hi_tsk_log_id__seq,public.act_evt_log_log_nr__seq TO baf_runtime;
CREATE ROLE justbaf_app LOGIN INHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE justbaf_control LOGIN INHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE justbaf_worker LOGIN INHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
GRANT baf_runtime TO justbaf_app;
GRANT baf_control_executor TO justbaf_control;
GRANT baf_identity_worker TO justbaf_worker;
COMMIT;
SQL
```

After the transaction commits, open an interactive **psql** session from Bash.

```bash
docker exec -it "$DB" psql -X -U postgres -d justbaf
```

Enter these **psql** commands one at a time. Use separate, generated passwords at the prompts and save them privately.

```text
\password justbaf_app
\password justbaf_control
\password justbaf_worker
\q
```

| Login | Only application role | Purpose |
|---|---|---|
| `justbaf_app` | `baf_runtime` | Workspace and business operations |
| `justbaf_control` | `baf_control_executor` | Administrative commands |
| `justbaf_worker` | `baf_identity_worker` | Invitation processing and account reconciliation |

### 6.5 Check the restored state

Run the following from Bash and compare with step 5.1.

```bash
docker exec -i "$DB" psql -X -U postgres -d justbaf -v ON_ERROR_STOP=1 <<'SQL'
BEGIN READ ONLY;
SELECT current_database(),current_setting('server_version');
SELECT version,success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 3;
SELECT name_,value_ FROM act_ge_property WHERE name_='schema.version';
SELECT t.tenant_key,t.status,count(m.id) AS active_memberships
FROM baf_tenant t LEFT JOIN baf_membership m ON m.tenant_id=t.id AND m.status='ACTIVE'
WHERE t.tenant_key='justjava' GROUP BY t.tenant_key,t.status;
SELECT d.title,d.state FROM baf_package_draft d JOIN baf_tenant t ON t.id=d.tenant_id
WHERE t.tenant_key='justjava' AND d.package_key='configured-expense';
SELECT count(*) AS platform_admins FROM baf_platform_entitlement WHERE status='ACTIVE';
SELECT state,count(*) FROM baf_identity_operation GROUP BY state;
SELECT count(*) AS control_functions FROM pg_proc WHERE pronamespace='public'::regnamespace
  AND prosecdef AND proowner='baf_control_owner'::regrole;
SELECT rolname,rolsuper,rolbypassrls,rolcreatedb,rolcreaterole,has_schema_privilege(oid,'public','CREATE') AS can_create,
       pg_has_role(oid,'baf_runtime','MEMBER') AS runtime,
       pg_has_role(oid,'baf_control_executor','MEMBER') AS control,
       pg_has_role(oid,'baf_identity_worker','MEMBER') AS worker
FROM pg_roles WHERE rolname IN ('justbaf_app','justbaf_control','justbaf_worker') ORDER BY rolname;
COMMIT;
SQL
```

Confirm the expected versions, membership and administrator counts, draft state, identity work and function ownership. For each new login, privileged flags and `can_create` must be false. Exactly one of `runtime`, `control` and `worker` should be true, matching the table. The [production database guard](../src/main/java/com/justjava/JustBAF/config/ProductionDatabaseGuard.java) rejects a privileged runtime login. Keep the control and worker logins free of direct application table grants.

**Rehearsal checkpoint.** If this is the rehearsal database, stop here. Keep it isolated. Repeat steps 4–6 with a fresh production resource and a new backup after pausing all source writes. Continue only on the verified final copy.

## 7. Connect the application to Coolify

1. In **Projects → JustBAF → Production**, select **New Resource → Application**. Choose the GitHub App or a read-only deploy key for the private repository. Grant access only to the intended repository.
2. Select the reviewed branch and the same Contabo server and destination network as the production database. Choose the **Dockerfile** build pack. If Coolify offers an immediate deployment, finish the settings below first.
3. Configure the following under **General**. Leave automatic deployments and public previews off during the move. If an earlier rehearsal claimed the production domain, remove that route before assigning it here.

| Coolify field | Value |
|---|---|
| Application name | `justbaf` |
| Branch | `deploy/contabo` |
| Base Directory | `/` |
| Dockerfile Location | `/Dockerfile` at the repository root |
| Domain | `https://justbaf.justjava.tech` |
| Ports Exposes | `9090` |
| Host port mapping | Leave blank |
| Replicas | `1` |
| Start command | Leave blank, use the image entry point |

With one exposed port, the proxy can use the default container port. Keep the domain's port field empty. The application should receive the original host and HTTPS scheme so Spring builds the correct redirects. Use a single replica initially because the application holds session state locally and includes the identity worker. See [Coolify Dockerfile deployments](https://coolify.io/docs/applications/builds/dockerfile).

## 8. Set runtime variables and health checks

Open **Environment Variables** for the production application. Use the following list as a template. Replace every `<...>` privately. For credentials, use the individual variable editor, turn off build-time availability, enable runtime availability, lock the value and choose **Literal** if it contains dollar signs. Do not put real secrets into this document, a committed environment file or preview environments. [Coolify environment variables](https://coolify.io/docs/applications/configuration/environment-variables)

```dotenv
# For a verified restore of this V11 database only. Replace every <...> privately in Coolify.
# Set application values as runtime only. Lock secrets and use Literal for values with dollar signs.
SPRING_PROFILES_ACTIVE=prod
SPRING_CONFIG_ADDITIONAL_LOCATION=file:/app/config/administration.yml
SERVER_PORT=9090
SPRING_FLYWAY_ENABLED=false
FLOWABLE_DATABASE_SCHEMA_UPDATE=false
JDBC_DATABASE_URL=jdbc:postgresql://<internal-postgres-host>:5432/justbaf
JDBC_DATABASE_USERNAME=justbaf_app
JDBC_DATABASE_PASSWORD=<runtime-password>
ISSUER_URI=https://ngcloak.justjava.tech/realms/ProcessManagement
KEYCLOAK_CLIENT_ID=processManager
KEYCLOAK_CLIENT_SECRET=<rotated-web-client-secret>

JUSTBAF_BOOTSTRAP_ENABLED=false
JUSTBAF_ADMINISTRATION_ENABLED=true
JUSTBAF_CONTROL_PLANE_ENABLED=true
CONTROL_PLANE_DB_URL=jdbc:postgresql://<internal-postgres-host>:5432/justbaf
CONTROL_PLANE_DB_USERNAME=justbaf_control
CONTROL_PLANE_DB_PASSWORD=<control-password>
CONTROL_PLANE_ACCEPTED_ACR=<verified-administrator-mfa-acr>

JUSTBAF_IAM_PREFLIGHT_ENABLED=true
KEYCLOAK_ADMIN_ISSUER=https://ngcloak.justjava.tech/realms/ProcessManagement
KEYCLOAK_ADMIN_CLIENT_ID=<read-only-iam-client-id>
KEYCLOAK_ADMIN_CLIENT_SECRET=<read-only-iam-secret>
KEYCLOAK_APPLICATION_CLIENT_UUID=<existing-web-client-internal-uuid>
KEYCLOAK_APPLICATION_CLIENT_ID=processManager
KEYCLOAK_MANAGED_USERS_GROUP_ID=<existing-managed-users-group-uuid>
JUSTBAF_INVITATIONS_ENABLED=true
JUSTBAF_ONBOARDING_REDIRECT_URI=https://justbaf.justjava.tech/onboarding

# Enable both switches only at cutover with the old application stopped.
JUSTBAF_IAM_PROVISIONING_ENABLED=false
KEYCLOAK_PROVISIONING_CLIENT_ID=<provisioning-client-id>
KEYCLOAK_PROVISIONING_CLIENT_SECRET=<provisioning-client-secret>
JUSTBAF_IDENTITY_WORKER_ENABLED=false
IDENTITY_WORKER_DB_URL=jdbc:postgresql://<internal-postgres-host>:5432/justbaf
IDENTITY_WORKER_DB_USERNAME=justbaf_worker
IDENTITY_WORKER_DB_PASSWORD=<worker-password>
```

### Check these values before deployment

- The three JDBC URLs use the same **internal PostgreSQL hostname** with different logins. Enter the hostname alone in place of `<internal-postgres-host>`. Keep the administrator username and password out of the JDBC URLs.
- Both issuer variables must match the existing realm exactly. Both application client ID fields use `processManager`. The separate `KEYCLOAK_APPLICATION_CLIENT_UUID` is the internal identifier of that client. Preserve the existing managed-users group UUID.
- Use the real administrative MFA assurance value for `CONTROL_PLANE_ACCEPTED_ACR`. Do not weaken the MFA requirement to make a sign-in succeed. Keep the reader and provisioning credentials separate.
- The Dockerfile copies [the administration template](../justbaf-deployment/config/administration-bootstrap.example.yml) to `/app/config/administration.yml`. The additional configuration location loads it. Do not copy the workstation's private configuration into the image.
- Keep `JUSTBAF_BOOTSTRAP_ENABLED=false`. The restored installation already has a platform administrator. Do not repeat the initial setup.
- `SPRING_FLYWAY_ENABLED=false` applies to this verified, already migrated V11 database. Flowable schema updates also stay off. Before any later release, review and apply required schema changes separately using the migration identity. If you instead enable Spring Flyway, [the production profile](../src/main/resources/application-prod.yml) requires separate `MIGRATION_DATABASE_USERNAME` and `MIGRATION_DATABASE_PASSWORD`. Never grant migration privileges to the runtime account.
- Leave provisioning and the worker disabled during verification. The invitation interface may still accept requests into the database. Restrict users during the maintenance window and avoid changes until cutover.

Under **Healthcheck**, enable an HTTP check with these initial settings. The runtime image includes `curl`. Adjust the start period after measuring startup time. See [Coolify health checks](https://coolify.io/docs/applications/configuration/health-checks).

| Field | Setting |
|---|---|
| Method and path | `GET /` |
| Internal port and expected status | `9090` and `200` |
| Interval and timeout | 30 seconds and 5 seconds |
| Retries and start period | 5 retries and 120 seconds |

## 9. Deploy and verify

1. Save the configuration and click **Deploy**. Check the Git commit in the deployment log. Confirm the image builds, the `prod` profile starts and the container passes its health check. Review runtime logs privately for missing configuration, schema mismatch, connection or permission errors.
2. Confirm Coolify issued a valid TLS certificate for `justbaf.justjava.tech`. From the VPS or another trusted terminal, run the following. The root should return 200 over verified HTTPS. Do not bypass certificate verification.

```bash
curl -fsS -o /dev/null -w 'HTTP %{http_code}\n' https://justbaf.justjava.tech/
```

3. Test the following journeys using separate private browser sessions. A successful landing-page check only verifies HTTP availability.

| Check | Expected result |
|---|---|
| Sign in | The browser visits the existing Keycloak realm and returns to `https://justbaf.justjava.tech/login/oauth2/code/keycloak`. |
| Platform administrator | Administration lists the existing JustJava tenant. No bootstrap or tenant creation is required. |
| Tenant administrator | JustJava Head Office shows the expected employees, memberships and roles. |
| Author | **Configuration → Configured expense approval** opens the existing draft. It remains outside published services until release. |
| Requester | The existing workspace opens with the expected access. An empty published catalogue is possible. |
| Invitations | `https://justbaf.justjava.tech/onboarding` opens the signed-in person's invitation page. Do not issue a new invitation during the check. |
| Sign out | The user returns to `https://justbaf.justjava.tech/`. Reopening a protected page requires authentication. |

## 10. Enable onboarding and hand over production

1. Confirm the old application and its worker remain stopped. Check the restored identity operations again. Investigate jobs marked `RUNNING`, `RETRY_WAIT` or `RECONCILIATION_REQUIRED` before allowing external actions. Review pending invitations to prevent duplicates.
2. Set **both** of the following variables in the production application, save and redeploy.

```dotenv
JUSTBAF_IAM_PROVISIONING_ENABLED=true
JUSTBAF_IDENTITY_WORKER_ENABLED=true
```

3. Confirm the new instance is healthy and the worker reports no IAM or database errors. Keep platform bootstrap disabled. Reopen user access. When you resume onboarding, use the existing tenant administrator to invite the Tester and have a different eligible administrator approve the invitation. See [tenant onboarding](tenant-onboarding-guide.md).
4. Record the final commit, deployment ID, database resource and backup location. Take a fresh off-server backup and test recovery, including roles. Remove temporary transfer copies according to your retention policy once recovery is verified. Keep the original source protected and offline for the agreed rollback window.

## Rollback and troubleshooting

**Before new production writes or external actions**, stop the new application and worker. Check that the original instance has valid credentials and approved callback URLs before restoring access to it. An app-only rollback to a previous Coolify image is appropriate only if that image supports the current schema and configuration.

**After new writes or external actions**, pause both sides. Back up the new database, inspect the audit log and reconcile changed memberships, invitations, Keycloak actions and business data before switching. An older database copy can silently lose those changes. Keep the existing realm and audit history intact.

| Symptom | Check first |
|---|---|
| Docker build stops at the credential check | Check both exact placeholders and the selected Git commit. |
| Proxy reports no available server | Inspect startup logs, port 9090, health check, proxy and destination network. |
| Invalid redirect or failed sign-out | Check the exact HTTPS host, callback path, onboarding URL and trailing slash on the post-logout entry. Verify proxy forwarding of the original HTTPS scheme. |
| Database connection fails | Confirm the private hostname, database name, destination network and the three login credentials. |
| Production database guard rejects startup | Check `justbaf_app` ownership and inherited privileges. Keep superuser and control roles separate. |
| Missing tables or schema mismatch | Verify the complete archive, Flyway history and Flowable version. Do not enable the local bootstrap to repair production. |
| Sign-in succeeds but no workspace appears | Check the issuer and user subject, tenant and membership status, and restored grants and row policies. |
| Invitations stay pending after cutover | Check both switches, the worker role, Keycloak provisioning permissions, managed group and SMTP. Check provider evidence before resending. |

For additional checks, see the [JustBAF testing guide](testing-guide.md) and [tenant onboarding API](api/tenant-onboarding.md).
