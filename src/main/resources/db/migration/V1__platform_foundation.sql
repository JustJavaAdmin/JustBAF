CREATE TABLE baf_tenant (
    id uuid PRIMARY KEY,
    tenant_key varchar(80) NOT NULL UNIQUE,
    name varchar(160) NOT NULL,
    status varchar(24) NOT NULL CHECK (status IN ('PROVISIONING','ACTIVE','SUSPENDED','OFFBOARDING','ARCHIVED')),
    revision bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE baf_organization (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES baf_tenant(id),
    code varchar(80) NOT NULL,
    name varchar(160) NOT NULL,
    UNIQUE (tenant_id,id), UNIQUE (tenant_id,code)
);

-- Identity is issuer + subject, never email or username.
CREATE TABLE baf_membership (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES baf_tenant(id),
    organization_id uuid NOT NULL,
    issuer varchar(512) NOT NULL,
    subject varchar(255) NOT NULL,
    display_name varchar(160) NOT NULL,
    status varchar(24) NOT NULL CHECK (status IN ('ACTIVE','REVOKED')),
    FOREIGN KEY (tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
    UNIQUE (tenant_id,id), UNIQUE (tenant_id,organization_id,issuer,subject)
);
CREATE INDEX baf_membership_identity ON baf_membership(issuer,subject,status);

CREATE TABLE baf_authority_grant (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    membership_id uuid NOT NULL,
    action varchar(100) NOT NULL,
    limit_amount numeric(19,4) NOT NULL CHECK (limit_amount >= 0),
    currency char(3) NOT NULL,
    valid_from timestamptz NOT NULL,
    valid_to timestamptz,
    FOREIGN KEY (tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
    FOREIGN KEY (tenant_id,membership_id) REFERENCES baf_membership(tenant_id,id),
    CHECK (valid_to IS NULL OR valid_to > valid_from)
);

-- Coarse R1 authorization guard: all authority mutations/completions serialize here.
CREATE TABLE baf_authorization_guard (
    tenant_id uuid PRIMARY KEY REFERENCES baf_tenant(id),
    revision bigint NOT NULL DEFAULT 0
);

CREATE TABLE baf_audit_event (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES baf_tenant(id),
    organization_id uuid NOT NULL,
    actor_id uuid NOT NULL,
    action varchar(100) NOT NULL,
    resource_id varchar(255) NOT NULL,
    outcome varchar(40) NOT NULL,
    correlation_id uuid NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id)
);
CREATE INDEX baf_audit_scope ON baf_audit_event(tenant_id,organization_id,occurred_at DESC);

CREATE TABLE baf_event_outbox (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES baf_tenant(id),
    organization_id uuid NOT NULL,
    event_type varchar(100) NOT NULL,
    schema_version integer NOT NULL DEFAULT 1,
    aggregate_id varchar(255) NOT NULL,
    correlation_id uuid NOT NULL,
    payload jsonb NOT NULL,
    state varchar(24) NOT NULL DEFAULT 'PENDING' CHECK (state IN ('PENDING','DELIVERED','FAILED')),
    occurred_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id)
);
CREATE INDEX baf_outbox_pending ON baf_event_outbox(occurred_at) WHERE state = 'PENDING';

-- Runtime roles must be non-owner and NOBYPASSRLS. SET LOCAL context prevents pool leakage.
ALTER TABLE baf_organization ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_organization FORCE ROW LEVEL SECURITY;
CREATE POLICY baf_org_scope ON baf_organization
    USING (tenant_id = nullif(current_setting('baf.tenant_id', true),'')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('baf.tenant_id', true),'')::uuid);

ALTER TABLE baf_authority_grant ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_authority_grant FORCE ROW LEVEL SECURITY;
CREATE POLICY baf_authority_scope ON baf_authority_grant
    USING (tenant_id = nullif(current_setting('baf.tenant_id', true),'')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('baf.tenant_id', true),'')::uuid);

ALTER TABLE baf_audit_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_audit_event FORCE ROW LEVEL SECURITY;
CREATE POLICY baf_audit_scope ON baf_audit_event
    USING (tenant_id = nullif(current_setting('baf.tenant_id', true),'')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('baf.tenant_id', true),'')::uuid);

ALTER TABLE baf_event_outbox ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_event_outbox FORCE ROW LEVEL SECURITY;
CREATE POLICY baf_outbox_scope ON baf_event_outbox
    USING (tenant_id = nullif(current_setting('baf.tenant_id', true),'')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('baf.tenant_id', true),'')::uuid);

CREATE FUNCTION baf_reject_evidence_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Business audit evidence is append-only';
END;
$$;
CREATE TRIGGER baf_audit_immutable BEFORE UPDATE OR DELETE ON baf_audit_event
    FOR EACH ROW EXECUTE FUNCTION baf_reject_evidence_mutation();
