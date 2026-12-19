ALTER TABLE baf_authority_grant ADD COLUMN status varchar(16) NOT NULL DEFAULT 'ACTIVE'
    CHECK (status IN ('ACTIVE','REVOKED'));
ALTER TABLE baf_authority_grant ADD COLUMN revision bigint NOT NULL DEFAULT 0;
ALTER TABLE baf_authority_grant ADD COLUMN created_by uuid;
ALTER TABLE baf_authority_grant ADD COLUMN creation_reason varchar(1000);
ALTER TABLE baf_authority_grant ADD COLUMN revoked_by uuid;
ALTER TABLE baf_authority_grant ADD COLUMN revoked_at timestamptz;
ALTER TABLE baf_authority_grant ADD COLUMN revocation_reason varchar(1000);
ALTER TABLE baf_authority_grant ADD FOREIGN KEY (tenant_id,created_by) REFERENCES baf_membership(tenant_id,id);
ALTER TABLE baf_authority_grant ADD FOREIGN KEY (tenant_id,revoked_by) REFERENCES baf_membership(tenant_id,id);

-- Application commands acquire this guard before reading authority. Database mutations
-- must participate too, including administrative SQL and future membership services.
CREATE FUNCTION baf_guard_authority_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE target_tenant uuid;
BEGIN
    IF TG_OP = 'DELETE' THEN target_tenant := OLD.tenant_id;
    ELSE target_tenant := NEW.tenant_id;
    END IF;
    IF TG_OP = 'UPDATE' AND (NEW.tenant_id <> OLD.tenant_id OR NEW.id <> OLD.id) THEN
        RAISE EXCEPTION 'Authority and membership identity cannot be relocated';
    END IF;
    PERFORM 1 FROM baf_authorization_guard WHERE tenant_id=target_tenant FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Authorization guard is required'; END IF;
    UPDATE baf_authorization_guard SET revision=revision+1 WHERE tenant_id=target_tenant;
    IF TG_OP = 'DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END;
$$;
CREATE TRIGGER baf_grant_mutation_guard BEFORE INSERT OR UPDATE OR DELETE ON baf_authority_grant
    FOR EACH ROW EXECUTE FUNCTION baf_guard_authority_mutation();
CREATE TRIGGER baf_membership_mutation_guard BEFORE UPDATE OR DELETE ON baf_membership
    FOR EACH ROW EXECUTE FUNCTION baf_guard_authority_mutation();
CREATE FUNCTION baf_guard_permission_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE target_tenant uuid;
BEGIN
    IF TG_OP = 'DELETE' THEN target_tenant := OLD.tenant_id; ELSE target_tenant := NEW.tenant_id; END IF;
    IF TG_OP = 'UPDATE' AND NEW.tenant_id <> OLD.tenant_id THEN
        RAISE EXCEPTION 'Permission tenant cannot be relocated';
    END IF;
    PERFORM 1 FROM baf_authorization_guard WHERE tenant_id=target_tenant FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Authorization guard is required'; END IF;
    UPDATE baf_authorization_guard SET revision=revision+1 WHERE tenant_id=target_tenant;
    IF TG_OP = 'DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END;
$$;
CREATE TRIGGER baf_permission_mutation_guard BEFORE INSERT OR UPDATE OR DELETE ON baf_module_permission
    FOR EACH ROW EXECUTE FUNCTION baf_guard_permission_mutation();

CREATE FUNCTION baf_guard_tenant_status_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM 1 FROM baf_authorization_guard WHERE tenant_id=OLD.id FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Authorization guard is required'; END IF;
    UPDATE baf_authorization_guard SET revision=revision+1 WHERE tenant_id=OLD.id;
    RETURN NEW;
END;
$$;
CREATE TRIGGER baf_tenant_status_mutation_guard BEFORE UPDATE OF status ON baf_tenant
    FOR EACH ROW EXECUTE FUNCTION baf_guard_tenant_status_mutation();
