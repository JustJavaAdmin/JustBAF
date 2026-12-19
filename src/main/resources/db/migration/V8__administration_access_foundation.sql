-- Additive access-discovery foundation. Provisioning writes remain disabled.
-- No existing author, approver or member is promoted to administrator.
CREATE TABLE baf_platform_entitlement (
    id uuid PRIMARY KEY,
    issuer varchar(512) NOT NULL,
    subject varchar(255) NOT NULL,
    status varchar(24) NOT NULL CHECK (status IN ('ACTIVE','REVOKED')),
    revision bigint NOT NULL DEFAULT 0 CHECK (revision >= 0),
    provenance varchar(512) NOT NULL CHECK (length(trim(provenance)) > 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (issuer,subject)
);
CREATE TABLE baf_tenant_administrator (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES baf_tenant(id),
    issuer varchar(512) NOT NULL,
    subject varchar(255) NOT NULL,
    status varchar(24) NOT NULL CHECK (status IN ('ACTIVE','REVOKED')),
    valid_from timestamptz NOT NULL DEFAULT now(),
    valid_to timestamptz,
    revision bigint NOT NULL DEFAULT 0 CHECK (revision >= 0),
    provenance varchar(512) NOT NULL CHECK (length(trim(provenance)) > 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK (valid_to IS NULL OR valid_to > valid_from),
    UNIQUE (tenant_id,issuer,subject)
);
CREATE INDEX baf_admin_identity ON baf_tenant_administrator(issuer,subject,status);
ALTER TABLE baf_platform_entitlement ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_platform_entitlement FORCE ROW LEVEL SECURITY;
ALTER TABLE baf_tenant_administrator ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_tenant_administrator FORCE ROW LEVEL SECURITY;
-- SELECT-only: ordinary runtime cannot INSERT/UPDATE/DELETE administrative rights.
CREATE POLICY baf_platform_entitlement_self_read ON baf_platform_entitlement FOR SELECT
 USING (issuer = current_setting('baf.issuer',true) AND subject = current_setting('baf.subject',true));
CREATE POLICY baf_tenant_administrator_self_read ON baf_tenant_administrator FOR SELECT
 USING (issuer = current_setting('baf.issuer',true) AND subject = current_setting('baf.subject',true));
REVOKE ALL ON baf_platform_entitlement,baf_tenant_administrator FROM PUBLIC;
