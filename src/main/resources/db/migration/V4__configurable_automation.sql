CREATE TABLE baf_module_permission (
    tenant_id uuid NOT NULL, organization_id uuid NOT NULL, membership_id uuid NOT NULL,
    permission varchar(100) NOT NULL, PRIMARY KEY(tenant_id,organization_id,membership_id,permission),
    FOREIGN KEY(tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
    FOREIGN KEY(tenant_id,membership_id) REFERENCES baf_membership(tenant_id,id)
);
CREATE TABLE baf_object_schema (
    id uuid PRIMARY KEY, tenant_id uuid NOT NULL, organization_id uuid NOT NULL,
    schema_key varchar(80) NOT NULL, title varchar(160) NOT NULL, version integer NOT NULL CHECK(version>0),
    definition jsonb NOT NULL, created_by uuid NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(tenant_id,id), UNIQUE(tenant_id,organization_id,schema_key,version),
    FOREIGN KEY(tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
    FOREIGN KEY(tenant_id,created_by) REFERENCES baf_membership(tenant_id,id)
);
CREATE TABLE baf_form_version (
    id uuid PRIMARY KEY, tenant_id uuid NOT NULL, organization_id uuid NOT NULL,
    form_key varchar(80) NOT NULL, title varchar(160) NOT NULL, version integer NOT NULL CHECK(version>0),
    schema_id uuid NOT NULL, definition jsonb NOT NULL, created_by uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(tenant_id,id),
    UNIQUE(tenant_id,organization_id,form_key,version),
    FOREIGN KEY(tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
    FOREIGN KEY(tenant_id,schema_id) REFERENCES baf_object_schema(tenant_id,id),
    FOREIGN KEY(tenant_id,created_by) REFERENCES baf_membership(tenant_id,id)
);
CREATE TABLE baf_business_object (
    id uuid PRIMARY KEY, tenant_id uuid NOT NULL, organization_id uuid NOT NULL, schema_id uuid NOT NULL,
    data jsonb NOT NULL, revision bigint NOT NULL DEFAULT 0, status varchar(24) NOT NULL DEFAULT 'ACTIVE',
    created_by uuid NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(tenant_id,id),
    FOREIGN KEY(tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
    FOREIGN KEY(tenant_id,schema_id) REFERENCES baf_object_schema(tenant_id,id),
    FOREIGN KEY(tenant_id,created_by) REFERENCES baf_membership(tenant_id,id)
);
CREATE TABLE baf_object_revision (
    tenant_id uuid NOT NULL, object_id uuid NOT NULL, revision bigint NOT NULL, data jsonb NOT NULL,
    actor_id uuid NOT NULL, occurred_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(tenant_id,object_id,revision),
    FOREIGN KEY(tenant_id,object_id) REFERENCES baf_business_object(tenant_id,id),
    FOREIGN KEY(tenant_id,actor_id) REFERENCES baf_membership(tenant_id,id)
);
CREATE TABLE baf_object_participant (
    tenant_id uuid NOT NULL, object_id uuid NOT NULL, membership_id uuid NOT NULL,
    PRIMARY KEY(tenant_id,object_id,membership_id),
    FOREIGN KEY(tenant_id,object_id) REFERENCES baf_business_object(tenant_id,id),
    FOREIGN KEY(tenant_id,membership_id) REFERENCES baf_membership(tenant_id,id)
);
CREATE TABLE baf_package_draft (
    id uuid PRIMARY KEY, tenant_id uuid NOT NULL, organization_id uuid NOT NULL,
    package_key varchar(80) NOT NULL, title varchar(160) NOT NULL, revision bigint NOT NULL DEFAULT 0,
    content jsonb NOT NULL, checksum char(64) NOT NULL,
    state varchar(24) NOT NULL CHECK(state IN ('DRAFT','VALIDATED','TESTED','REVIEW','APPROVED','PUBLISHED')),
    test_report jsonb, approved_by uuid, approved_checksum char(64),
    created_by uuid NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(tenant_id,id),
    FOREIGN KEY(tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
    FOREIGN KEY(tenant_id,created_by) REFERENCES baf_membership(tenant_id,id),
    FOREIGN KEY(tenant_id,approved_by) REFERENCES baf_membership(tenant_id,id),
    CHECK(approved_by IS NULL OR approved_by<>created_by)
);
CREATE TABLE baf_package_version (
    id uuid PRIMARY KEY, tenant_id uuid NOT NULL, organization_id uuid NOT NULL, draft_id uuid NOT NULL,
    package_key varchar(80) NOT NULL, title varchar(160) NOT NULL, version integer NOT NULL,
    manifest jsonb NOT NULL, checksum char(64) NOT NULL, prepared_xml bytea NOT NULL,
    preparation_version varchar(24) NOT NULL,
    definition_id varchar(255) NOT NULL, created_by uuid NOT NULL, approved_by uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(tenant_id,id), UNIQUE(tenant_id,draft_id),
    UNIQUE(tenant_id,organization_id,package_key,version), CHECK(created_by<>approved_by),
    FOREIGN KEY(tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
    FOREIGN KEY(tenant_id,draft_id) REFERENCES baf_package_draft(tenant_id,id),
    FOREIGN KEY(tenant_id,created_by) REFERENCES baf_membership(tenant_id,id),
    FOREIGN KEY(tenant_id,approved_by) REFERENCES baf_membership(tenant_id,id)
);
CREATE TABLE baf_package_activation (
    tenant_id uuid NOT NULL, organization_id uuid NOT NULL, package_key varchar(80) NOT NULL,
    package_version_id uuid NOT NULL, revision bigint NOT NULL DEFAULT 0,
    PRIMARY KEY(tenant_id,organization_id,package_key),
    FOREIGN KEY(tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
    FOREIGN KEY(tenant_id,package_version_id) REFERENCES baf_package_version(tenant_id,id)
);
CREATE TABLE baf_workflow_instance (
    id uuid PRIMARY KEY, tenant_id uuid NOT NULL, organization_id uuid NOT NULL, package_version_id uuid NOT NULL,
    object_id uuid NOT NULL, initiator_id uuid NOT NULL, engine_instance_id varchar(255),
    command_key uuid NOT NULL, command_hash char(64) NOT NULL, correlation_id uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(tenant_id,id), UNIQUE(tenant_id,initiator_id,command_key), UNIQUE(tenant_id,engine_instance_id),
    FOREIGN KEY(tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
    FOREIGN KEY(tenant_id,package_version_id) REFERENCES baf_package_version(tenant_id,id),
    FOREIGN KEY(tenant_id,object_id) REFERENCES baf_business_object(tenant_id,id),
    FOREIGN KEY(tenant_id,initiator_id) REFERENCES baf_membership(tenant_id,id)
);
CREATE TABLE baf_workflow_action (
    id uuid PRIMARY KEY, tenant_id uuid NOT NULL, instance_id uuid NOT NULL, task_id varchar(255) NOT NULL,
    activity_id varchar(128) NOT NULL, actor_id uuid NOT NULL, actor_name varchar(160) NOT NULL,
    action varchar(24) NOT NULL, comments varchar(2000) NOT NULL,
    command_key uuid NOT NULL, command_hash char(64) NOT NULL, object_revision bigint NOT NULL,
    authority_evidence jsonb NOT NULL, occurred_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(tenant_id,task_id), UNIQUE(tenant_id,actor_id,command_key),
    FOREIGN KEY(tenant_id,instance_id) REFERENCES baf_workflow_instance(tenant_id,id),
    FOREIGN KEY(tenant_id,actor_id) REFERENCES baf_membership(tenant_id,id)
);
CREATE TABLE baf_workflow_participant (
    tenant_id uuid NOT NULL, instance_id uuid NOT NULL, membership_id uuid NOT NULL,
    PRIMARY KEY(tenant_id,instance_id,membership_id),
    FOREIGN KEY(tenant_id,instance_id) REFERENCES baf_workflow_instance(tenant_id,id),
    FOREIGN KEY(tenant_id,membership_id) REFERENCES baf_membership(tenant_id,id)
);
DO $$
DECLARE n text;
BEGIN
    FOREACH n IN ARRAY ARRAY['baf_module_permission','baf_object_schema','baf_form_version',
      'baf_business_object','baf_object_revision','baf_object_participant','baf_package_draft','baf_package_version',
      'baf_package_activation','baf_workflow_instance','baf_workflow_action','baf_workflow_participant'] LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY',n);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY',n);
        EXECUTE format('CREATE POLICY tenant_scope ON %I USING (tenant_id=nullif(current_setting(''baf.tenant_id'',true),'''')::uuid) WITH CHECK (tenant_id=nullif(current_setting(''baf.tenant_id'',true),'''')::uuid)',n);
    END LOOP;
    FOREACH n IN ARRAY ARRAY['baf_object_schema','baf_form_version','baf_object_revision','baf_package_version','baf_workflow_action'] LOOP
        EXECUTE format('CREATE TRIGGER immutable_content BEFORE UPDATE OR DELETE ON %I FOR EACH ROW EXECUTE FUNCTION baf_reject_evidence_mutation()',n);
    END LOOP;
END;
$$;
CREATE INDEX baf_workflow_participant_lookup ON baf_workflow_instance(tenant_id,organization_id,initiator_id,created_at DESC);
CREATE INDEX baf_workflow_actor ON baf_workflow_action(tenant_id,actor_id,instance_id);
CREATE FUNCTION baf_protect_package_draft() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (NEW.tenant_id,NEW.organization_id,NEW.package_key,NEW.created_by) IS DISTINCT FROM
       (OLD.tenant_id,OLD.organization_id,OLD.package_key,OLD.created_by) THEN
        RAISE EXCEPTION 'Package identity cannot change';
    END IF;
    IF OLD.state IN ('APPROVED','PUBLISHED') AND
       (NEW.content,NEW.checksum,NEW.title) IS DISTINCT FROM (OLD.content,OLD.checksum,OLD.title) THEN
        RAISE EXCEPTION 'Approved package content is immutable';
    END IF;
    IF OLD.state='PUBLISHED' AND NEW IS DISTINCT FROM OLD THEN
        RAISE EXCEPTION 'Published draft is immutable';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER draft_identity BEFORE UPDATE ON baf_package_draft
    FOR EACH ROW EXECUTE FUNCTION baf_protect_package_draft();
