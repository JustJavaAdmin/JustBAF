ALTER TABLE baf_membership ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_membership FORCE ROW LEVEL SECURITY;
CREATE POLICY membership_scope ON baf_membership
    USING ((issuer=current_setting('baf.issuer',true) AND subject=current_setting('baf.subject',true))
        OR tenant_id=nullif(current_setting('baf.tenant_id',true),'')::uuid)
    WITH CHECK (tenant_id=nullif(current_setting('baf.tenant_id',true),'')::uuid);
ALTER TABLE baf_authorization_guard ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_authorization_guard FORCE ROW LEVEL SECURITY;
CREATE POLICY guard_scope ON baf_authorization_guard
    USING (tenant_id=nullif(current_setting('baf.tenant_id',true),'')::uuid)
    WITH CHECK (tenant_id=nullif(current_setting('baf.tenant_id',true),'')::uuid);

-- Security boundary evidence can exist without an active membership/tenant.
-- Its readers are restricted operational identities; never exposed by workspace APIs.
CREATE TABLE baf_security_denial (
    id uuid PRIMARY KEY,
    issuer varchar(512) NOT NULL,
    subject varchar(255) NOT NULL,
    route varchar(500) NOT NULL,
    correlation_id uuid NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER baf_security_denial_immutable BEFORE UPDATE OR DELETE ON baf_security_denial
    FOR EACH ROW EXECUTE FUNCTION baf_reject_evidence_mutation();
