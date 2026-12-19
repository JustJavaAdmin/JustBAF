CREATE TABLE baf_command_receipt (
    tenant_id uuid NOT NULL,organization_id uuid NOT NULL,actor_id uuid NOT NULL,command_key uuid NOT NULL,
    operation varchar(80) NOT NULL,payload_hash char(64) NOT NULL,result varchar(512) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),PRIMARY KEY(tenant_id,organization_id,actor_id,command_key),
    FOREIGN KEY(tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
    FOREIGN KEY(tenant_id,actor_id) REFERENCES baf_membership(tenant_id,id)
);
ALTER TABLE baf_command_receipt ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_command_receipt FORCE ROW LEVEL SECURITY;
CREATE POLICY baf_command_scope ON baf_command_receipt
    USING(tenant_id=nullif(current_setting('baf.tenant_id',true),'')::uuid)
    WITH CHECK(tenant_id=nullif(current_setting('baf.tenant_id',true),'')::uuid);
CREATE TRIGGER baf_command_immutable BEFORE UPDATE OR DELETE ON baf_command_receipt
    FOR EACH ROW EXECUTE FUNCTION baf_reject_evidence_mutation();
