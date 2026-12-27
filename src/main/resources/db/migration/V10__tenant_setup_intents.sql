-- Additive local tenant intent. Does not activate a tenant, send an invitation or grant membership.
CREATE TABLE baf_platform_guard (
 singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton), revision bigint NOT NULL DEFAULT 0
);
INSERT INTO baf_platform_guard(singleton) VALUES (true);
ALTER TABLE baf_platform_guard ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_platform_guard FORCE ROW LEVEL SECURITY;
CREATE TABLE baf_control_command (
 issuer varchar(512) NOT NULL, subject varchar(255) NOT NULL, command_key uuid NOT NULL,
 operation varchar(64) NOT NULL CHECK (operation='TENANT_SETUP_CREATE'), payload jsonb NOT NULL CHECK (jsonb_typeof(payload)='object'),
 result_id uuid NOT NULL REFERENCES baf_tenant(id), occurred_at timestamptz NOT NULL DEFAULT now(),
 PRIMARY KEY (issuer,subject,command_key)
);
CREATE TABLE baf_tenant_setup (
 id uuid PRIMARY KEY, tenant_id uuid NOT NULL UNIQUE REFERENCES baf_tenant(id), organization_id uuid NOT NULL,
 time_zone varchar(100) NOT NULL, currency char(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
 administrator_name varchar(160) NOT NULL, administrator_email varchar(254) NOT NULL,
 state varchar(48) NOT NULL DEFAULT 'WAITING_FOR_IDENTITY_PROVISIONING' CHECK (state='WAITING_FOR_IDENTITY_PROVISIONING'),
 revision bigint NOT NULL DEFAULT 0, requested_issuer varchar(512) NOT NULL, requested_subject varchar(255) NOT NULL,
 command_key uuid NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
 FOREIGN KEY (tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),
 FOREIGN KEY (requested_issuer,requested_subject,command_key) REFERENCES baf_control_command(issuer,subject,command_key),
 UNIQUE (tenant_id,id)
);
CREATE TABLE baf_control_audit (
 id uuid PRIMARY KEY, tenant_id uuid NOT NULL REFERENCES baf_tenant(id), issuer varchar(512) NOT NULL,
 subject varchar(255) NOT NULL, command_key uuid NOT NULL, action varchar(100) NOT NULL,
 resource_id uuid NOT NULL, reason varchar(1000) NOT NULL, occurred_at timestamptz NOT NULL DEFAULT now(),
 FOREIGN KEY (issuer,subject,command_key) REFERENCES baf_control_command(issuer,subject,command_key)
);
CREATE INDEX baf_tenant_inventory ON baf_tenant(created_at DESC,id DESC);
CREATE INDEX baf_control_audit_scope ON baf_control_audit(tenant_id,occurred_at DESC,id DESC);
ALTER TABLE baf_control_command ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_control_command FORCE ROW LEVEL SECURITY;
ALTER TABLE baf_tenant_setup ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_tenant_setup FORCE ROW LEVEL SECURITY;
ALTER TABLE baf_control_audit ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_control_audit FORCE ROW LEVEL SECURITY;
REVOKE ALL ON baf_platform_guard,baf_control_command,baf_tenant_setup,baf_control_audit FROM PUBLIC;
CREATE TRIGGER baf_control_command_immutable BEFORE UPDATE OR DELETE ON baf_control_command
 FOR EACH ROW EXECUTE FUNCTION baf_reject_evidence_mutation();
CREATE TRIGGER baf_control_audit_immutable BEFORE UPDATE OR DELETE ON baf_control_audit
 FOR EACH ROW EXECUTE FUNCTION baf_reject_evidence_mutation();
-- External/deployment entitlement revocation participates in the same command boundary.
CREATE FUNCTION baf_guard_platform_entitlement() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog AS $$
BEGIN
 PERFORM 1 FROM public.baf_platform_guard WHERE singleton FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'Platform guard required'; END IF;
 UPDATE public.baf_platform_guard SET revision=revision+1 WHERE singleton;
 IF TG_OP='DELETE' THEN RETURN OLD; END IF;
 IF NEW.id<>OLD.id OR NEW.issuer<>OLD.issuer OR NEW.subject<>OLD.subject THEN
  RAISE EXCEPTION 'Platform identity cannot be relocated'; END IF;
 RETURN NEW;
END;
$$;
CREATE TRIGGER baf_platform_entitlement_guard BEFORE UPDATE OR DELETE ON baf_platform_entitlement
 FOR EACH ROW EXECUTE FUNCTION baf_guard_platform_entitlement();

CREATE FUNCTION baf_require_platform_actor(p_issuer text,p_subject text) RETURNS void
LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$
BEGIN
 IF NOT EXISTS (SELECT 1 FROM public.baf_platform_entitlement e WHERE e.issuer=p_issuer AND e.subject=p_subject AND e.status='ACTIVE') THEN
  RAISE EXCEPTION 'Active platform entitlement required' USING ERRCODE='42501'; END IF;
END;
$$;
CREATE FUNCTION baf_create_tenant_setup(p_issuer text,p_subject text,p_command uuid,p_payload jsonb)
RETURNS TABLE(tenant_id uuid,setup_id uuid,replayed boolean)
LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$
DECLARE existing public.baf_control_command%ROWTYPE; canonical jsonb; target uuid; org uuid; setup uuid;
BEGIN
 IF p_command IS NULL OR p_payload IS NULL OR jsonb_typeof(p_payload)<>'object' THEN
  RAISE EXCEPTION 'A typed tenant setup command is required' USING ERRCODE='22023'; END IF;
 IF NOT p_payload ?& ARRAY['tenantKey','tenantName','organizationCode','organizationName','timeZone','currency','administratorName','administratorEmail','reason']
   OR p_payload - ARRAY['tenantKey','tenantName','organizationCode','organizationName','timeZone','currency','administratorName','administratorEmail','reason'] <> '{}'::jsonb THEN
  RAISE EXCEPTION 'Unexpected or missing tenant setup fields' USING ERRCODE='22023'; END IF;
 IF EXISTS (SELECT 1 FROM jsonb_each(p_payload) v WHERE jsonb_typeof(v.value)<>'string') THEN
  RAISE EXCEPTION 'Tenant setup fields must be strings' USING ERRCODE='22023'; END IF;
 canonical := jsonb_build_object('tenantKey',lower(btrim(p_payload->>'tenantKey')),'tenantName',btrim(p_payload->>'tenantName'),
  'organizationCode',upper(btrim(p_payload->>'organizationCode')),'organizationName',btrim(p_payload->>'organizationName'),
  'timeZone',btrim(p_payload->>'timeZone'),'currency',upper(btrim(p_payload->>'currency')),
  'administratorName',btrim(p_payload->>'administratorName'),'administratorEmail',btrim(p_payload->>'administratorEmail'),'reason',btrim(p_payload->>'reason'));
 IF (canonical->>'tenantKey') !~ '^[a-z][a-z0-9-]{2,79}$' OR (canonical->>'organizationCode') !~ '^[A-Z][A-Z0-9_-]{1,79}$'
  OR length(canonical->>'tenantName') NOT BETWEEN 1 AND 160 OR length(canonical->>'organizationName') NOT BETWEEN 1 AND 160
  OR length(canonical->>'administratorName') NOT BETWEEN 1 AND 160 OR length(canonical->>'administratorEmail') NOT BETWEEN 3 AND 254
  OR (canonical->>'administratorEmail') !~ '^[^[:space:]@]+@[^[:space:]@]+[.][^[:space:]@]+$'
  OR (canonical->>'currency') !~ '^[A-Z]{3}$' OR length(canonical->>'reason') NOT BETWEEN 1 AND 1000
  OR length(canonical->>'timeZone')>100 OR NOT EXISTS(SELECT 1 FROM pg_timezone_names WHERE name=canonical->>'timeZone') THEN
  RAISE EXCEPTION 'Tenant setup validation failed' USING ERRCODE='22023'; END IF;
 PERFORM 1 FROM public.baf_platform_guard WHERE singleton FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'Platform guard missing' USING ERRCODE='55000'; END IF;
 PERFORM public.baf_require_platform_actor(p_issuer,p_subject);
 SELECT * INTO existing FROM public.baf_control_command c WHERE c.issuer=p_issuer AND c.subject=p_subject AND c.command_key=p_command;
 IF FOUND THEN
  IF existing.operation<>'TENANT_SETUP_CREATE' OR existing.payload<>canonical THEN
   RAISE EXCEPTION 'Command key reused with different input' USING ERRCODE='55000'; END IF;
  SELECT s.id INTO setup FROM public.baf_tenant_setup s WHERE s.tenant_id=existing.result_id;
  RETURN QUERY SELECT existing.result_id,setup,true; RETURN;
 END IF;
 target:=gen_random_uuid(); org:=gen_random_uuid(); setup:=gen_random_uuid();
 INSERT INTO public.baf_tenant(id,tenant_key,name,status) VALUES(target,canonical->>'tenantKey',canonical->>'tenantName','PROVISIONING');
 INSERT INTO public.baf_authorization_guard(tenant_id) VALUES(target);
 INSERT INTO public.baf_organization(id,tenant_id,code,name) VALUES(org,target,canonical->>'organizationCode',canonical->>'organizationName');
 INSERT INTO public.baf_control_command(issuer,subject,command_key,operation,payload,result_id)
  VALUES(p_issuer,p_subject,p_command,'TENANT_SETUP_CREATE',canonical,target);
 INSERT INTO public.baf_tenant_setup(id,tenant_id,organization_id,time_zone,currency,administrator_name,administrator_email,requested_issuer,requested_subject,command_key)
  VALUES(setup,target,org,canonical->>'timeZone',canonical->>'currency',canonical->>'administratorName',canonical->>'administratorEmail',p_issuer,p_subject,p_command);
 INSERT INTO public.baf_control_audit(id,tenant_id,issuer,subject,command_key,action,resource_id,reason)
  VALUES(gen_random_uuid(),target,p_issuer,p_subject,p_command,'TenantSetupCreated',setup,canonical->>'reason');
 UPDATE public.baf_platform_guard SET revision=revision+1 WHERE singleton;
 RETURN QUERY SELECT target,setup,false;
END;
$$;
CREATE FUNCTION baf_search_platform_tenants(p_issuer text,p_subject text,p_query text,p_status text,p_before timestamptz,p_before_id uuid,p_limit integer)
RETURNS TABLE(id uuid,tenant_key text,name text,status text,revision bigint,created_at timestamptz,setup_id uuid,setup_state text)
LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$
BEGIN
 PERFORM public.baf_require_platform_actor(p_issuer,p_subject);
 IF p_limit IS NULL OR p_limit<1 OR p_limit>50 OR length(coalesce(p_query,''))>160 OR (p_before IS NULL)<>(p_before_id IS NULL)
  OR (p_status IS NOT NULL AND p_status NOT IN ('PROVISIONING','ACTIVE','SUSPENDED','OFFBOARDING','ARCHIVED')) THEN
  RAISE EXCEPTION 'Invalid inventory filters' USING ERRCODE='22023'; END IF;
 RETURN QUERY SELECT t.id,t.tenant_key::text,t.name::text,t.status::text,t.revision,t.created_at,s.id,s.state::text
 FROM public.baf_tenant t LEFT JOIN public.baf_tenant_setup s ON s.tenant_id=t.id
 WHERE (p_query IS NULL OR position(lower(p_query) in lower(t.tenant_key || ' ' || t.name))>0)
  AND (p_status IS NULL OR t.status=p_status) AND (p_before IS NULL OR (t.created_at,t.id)<(p_before,p_before_id))
 ORDER BY t.created_at DESC,t.id DESC LIMIT p_limit+1;
END;
$$;
CREATE FUNCTION baf_platform_tenant_detail(p_issuer text,p_subject text,p_tenant uuid)
RETURNS TABLE(id uuid,tenant_key text,name text,status text,revision bigint,created_at timestamptz,setup_id uuid,setup_state text,
 organization_name text,organization_code text,time_zone text,currency text,administrator_name text,administrator_email text)
LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$
BEGIN
 PERFORM public.baf_require_platform_actor(p_issuer,p_subject);
 RETURN QUERY SELECT t.id,t.tenant_key::text,t.name::text,t.status::text,t.revision,t.created_at,s.id,s.state::text,
  o.name::text,o.code::text,s.time_zone::text,s.currency::text,s.administrator_name::text,s.administrator_email::text
 FROM public.baf_tenant t LEFT JOIN public.baf_tenant_setup s ON s.tenant_id=t.id
 LEFT JOIN public.baf_organization o ON o.tenant_id=s.tenant_id AND o.id=s.organization_id WHERE t.id=p_tenant;
END;
$$;
REVOKE ALL ON FUNCTION baf_require_platform_actor(text,text),baf_create_tenant_setup(text,text,uuid,jsonb),
 baf_search_platform_tenants(text,text,text,text,timestamptz,uuid,integer),baf_platform_tenant_detail(text,text,uuid) FROM PUBLIC;
