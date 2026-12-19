CREATE TABLE baf_process_release (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL REFERENCES baf_tenant(id),
    package_key varchar(100) NOT NULL,
    version integer NOT NULL CHECK (version > 0),
    definition_id varchar(255) NOT NULL,
    artifact_sha256 char(64) NOT NULL,
    schema_version integer NOT NULL,
    form_version integer NOT NULL,
    status varchar(24) NOT NULL CHECK (status IN ('PUBLISHED','DEPRECATED','RETIRED')),
    UNIQUE (tenant_id,id), UNIQUE (tenant_id,package_key,version)
);
CREATE TABLE baf_active_release (
    tenant_id uuid NOT NULL,
    package_key varchar(100) NOT NULL,
    release_id uuid NOT NULL,
    PRIMARY KEY (tenant_id,package_key),
    FOREIGN KEY (tenant_id,release_id) REFERENCES baf_process_release(tenant_id,id)
);
CREATE FUNCTION baf_release_immutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' OR (NEW.definition_id, NEW.artifact_sha256, NEW.version, NEW.tenant_id,
        NEW.schema_version, NEW.form_version, NEW.package_key) IS DISTINCT FROM
        (OLD.definition_id, OLD.artifact_sha256, OLD.version, OLD.tenant_id,
        OLD.schema_version, OLD.form_version, OLD.package_key) THEN
        RAISE EXCEPTION 'Published release content is immutable';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER baf_release_immutable BEFORE UPDATE OR DELETE ON baf_process_release
    FOR EACH ROW EXECUTE FUNCTION baf_release_immutable();

CREATE TABLE baf_request (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    release_id uuid NOT NULL,
    initiator_id uuid NOT NULL,
    approver_id uuid NOT NULL,
    purpose varchar(500) NOT NULL,
    amount numeric(19,2) NOT NULL CHECK (amount > 0),
    currency char(3) NOT NULL CHECK (currency='NGN'),
    data jsonb NOT NULL,
    process_instance_id varchar(255),
    outcome varchar(24) NOT NULL CHECK (outcome IN ('PENDING','APPROVED','REJECTED')),
    revision bigint NOT NULL DEFAULT 0,
    idempotency_key uuid NOT NULL,
    request_hash char(64) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (tenant_id,id), UNIQUE (tenant_id,initiator_id,idempotency_key),
    FOREIGN KEY (tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
    FOREIGN KEY (tenant_id,release_id) REFERENCES baf_process_release(tenant_id,id),
    FOREIGN KEY (tenant_id,initiator_id) REFERENCES baf_membership(tenant_id,id),
    FOREIGN KEY (tenant_id,approver_id) REFERENCES baf_membership(tenant_id,id)
);
CREATE INDEX baf_request_participants ON baf_request(tenant_id,organization_id,initiator_id,created_at DESC);
CREATE INDEX baf_request_approver ON baf_request(tenant_id,organization_id,approver_id,outcome);

CREATE TABLE baf_task_action (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL,
    request_id uuid NOT NULL,
    task_id varchar(255) NOT NULL,
    actor_id uuid NOT NULL,
    action varchar(24) NOT NULL CHECK (action IN ('APPROVE','REJECT')),
    comments varchar(2000) NOT NULL,
    idempotency_key uuid NOT NULL,
    request_hash char(64) NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (tenant_id,task_id), UNIQUE (tenant_id,actor_id,idempotency_key),
    FOREIGN KEY (tenant_id,request_id) REFERENCES baf_request(tenant_id,id),
    FOREIGN KEY (tenant_id,actor_id) REFERENCES baf_membership(tenant_id,id)
);
CREATE TRIGGER baf_task_action_immutable BEFORE UPDATE OR DELETE ON baf_task_action
    FOR EACH ROW EXECUTE FUNCTION baf_reject_evidence_mutation();

DO $$
DECLARE table_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY['baf_process_release','baf_active_release','baf_request','baf_task_action'] LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY',table_name);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY',table_name);
        EXECUTE format('CREATE POLICY tenant_scope ON %I USING (tenant_id = nullif(current_setting(''baf.tenant_id'',true),'''')::uuid) WITH CHECK (tenant_id = nullif(current_setting(''baf.tenant_id'',true),'''')::uuid)',table_name);
    END LOOP;
END;
$$;
