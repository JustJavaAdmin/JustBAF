-- Bootstrap starts disabled. Approval and role setup are separate deployment steps.
CREATE TABLE baf_bootstrap_control (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    state varchar(16) NOT NULL DEFAULT 'DISABLED' CHECK (state IN ('DISABLED','READY','CONSUMED')),
    approved_issuer varchar(512), approved_subject varchar(255), approved_by varchar(255),
    expires_at timestamptz, consumed_at timestamptz,
    entitlement_id uuid REFERENCES baf_platform_entitlement(id),
    CHECK (state='DISABLED' OR (approved_issuer IS NOT NULL AND approved_subject IS NOT NULL AND approved_by IS NOT NULL AND length(trim(approved_issuer))>0 AND length(trim(approved_subject))>0
        AND length(trim(approved_by))>0 AND expires_at IS NOT NULL)),
    CHECK ((state='CONSUMED') = (consumed_at IS NOT NULL AND entitlement_id IS NOT NULL))
);
INSERT INTO baf_bootstrap_control(singleton) VALUES (true);
CREATE TABLE baf_administration_receipt (
    issuer varchar(512) NOT NULL, subject varchar(255) NOT NULL, command_key uuid NOT NULL,
    operation varchar(64) NOT NULL CHECK (operation='PLATFORM_BOOTSTRAP'),
    result_id uuid NOT NULL REFERENCES baf_platform_entitlement(id),
    occurred_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (issuer,subject,command_key)
);
CREATE TABLE baf_administration_audit (
    id uuid PRIMARY KEY, issuer varchar(512) NOT NULL, subject varchar(255) NOT NULL,
    action varchar(100) NOT NULL, resource_id uuid NOT NULL, command_key uuid NOT NULL,
    approval_reference varchar(255) NOT NULL, occurred_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (issuer,subject,command_key) REFERENCES baf_administration_receipt(issuer,subject,command_key)
);
CREATE TRIGGER baf_admin_receipt_immutable BEFORE UPDATE OR DELETE ON baf_administration_receipt
 FOR EACH ROW EXECUTE FUNCTION baf_reject_evidence_mutation();
CREATE TRIGGER baf_admin_audit_immutable BEFORE UPDATE OR DELETE ON baf_administration_audit
 FOR EACH ROW EXECUTE FUNCTION baf_reject_evidence_mutation();
ALTER TABLE baf_bootstrap_control ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_bootstrap_control FORCE ROW LEVEL SECURITY;
ALTER TABLE baf_administration_receipt ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_administration_receipt FORCE ROW LEVEL SECURITY;
ALTER TABLE baf_administration_audit ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_administration_audit FORCE ROW LEVEL SECURITY;
REVOKE ALL ON baf_bootstrap_control,baf_administration_receipt,baf_administration_audit FROM PUBLIC;

-- SECURITY INVOKER until the reviewed deployment script assigns a dedicated NOLOGIN
-- owner, installs its narrow RLS policies and changes these to SECURITY DEFINER.
CREATE FUNCTION baf_bootstrap_readiness(p_issuer text,p_subject text) RETURNS text
LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$
DECLARE b public.baf_bootstrap_control%ROWTYPE;
BEGIN
 SELECT * INTO b FROM public.baf_bootstrap_control WHERE singleton;
 IF b.state='DISABLED' THEN RETURN 'DISABLED'; END IF;
 IF b.approved_issuer IS DISTINCT FROM p_issuer OR b.approved_subject IS DISTINCT FROM p_subject THEN
   RETURN 'NOT_ELIGIBLE'; END IF;
 IF b.state='CONSUMED' THEN RETURN 'CONSUMED'; END IF;
 IF b.expires_at <= statement_timestamp() THEN RETURN 'EXPIRED'; END IF;
 IF EXISTS (SELECT 1 FROM public.baf_platform_entitlement) THEN RETURN 'EXISTING_PLATFORM'; END IF;
 RETURN 'READY';
END;
$$;
CREATE FUNCTION baf_consume_platform_bootstrap(p_issuer text,p_subject text,p_command uuid)
RETURNS TABLE(entitlement_id uuid,replayed boolean)
LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$
DECLARE b public.baf_bootstrap_control%ROWTYPE; existing public.baf_administration_receipt%ROWTYPE; result uuid;
BEGIN
 IF p_command IS NULL OR p_issuer IS NULL OR p_subject IS NULL THEN
   RAISE EXCEPTION 'Bootstrap identity and command required' USING ERRCODE='22023'; END IF;
 SELECT * INTO b FROM public.baf_bootstrap_control WHERE singleton FOR UPDATE;
 IF b.approved_issuer IS DISTINCT FROM p_issuer OR b.approved_subject IS DISTINCT FROM p_subject THEN
   RAISE EXCEPTION 'Bootstrap identity not approved' USING ERRCODE='42501'; END IF;
 SELECT * INTO existing FROM public.baf_administration_receipt
  WHERE issuer=p_issuer AND subject=p_subject AND command_key=p_command;
 IF FOUND THEN
   IF NOT EXISTS (SELECT 1 FROM public.baf_platform_entitlement e WHERE e.id=existing.result_id AND e.status='ACTIVE') THEN
     RAISE EXCEPTION 'Platform entitlement unavailable' USING ERRCODE='42501'; END IF;
   RETURN QUERY SELECT existing.result_id,true; RETURN;
 END IF;
 IF b.state <> 'READY' OR b.expires_at <= clock_timestamp() THEN
   RAISE EXCEPTION 'Bootstrap disabled, expired or already consumed' USING ERRCODE='55000'; END IF;
 IF EXISTS (SELECT 1 FROM public.baf_platform_entitlement) THEN
   RAISE EXCEPTION 'Existing platform requires controlled recovery' USING ERRCODE='55000'; END IF;
 result := gen_random_uuid();
 INSERT INTO public.baf_platform_entitlement(id,issuer,subject,status,provenance)
  VALUES (result,p_issuer,p_subject,'ACTIVE','Controlled bootstrap: ' || b.approved_by);
 INSERT INTO public.baf_administration_receipt(issuer,subject,command_key,operation,result_id)
  VALUES (p_issuer,p_subject,p_command,'PLATFORM_BOOTSTRAP',result);
 INSERT INTO public.baf_administration_audit(id,issuer,subject,action,resource_id,command_key,approval_reference)
  VALUES (gen_random_uuid(),p_issuer,p_subject,'PlatformBootstrapConsumed',result,p_command,b.approved_by);
 UPDATE public.baf_bootstrap_control SET state='CONSUMED',consumed_at=clock_timestamp(),entitlement_id=result WHERE singleton;
 RETURN QUERY SELECT result,false;
END;
$$;
REVOKE ALL ON FUNCTION baf_bootstrap_readiness(text,text) FROM PUBLIC;
REVOKE ALL ON FUNCTION baf_consume_platform_bootstrap(text,text,uuid) FROM PUBLIC;

CREATE FUNCTION baf_preserve_consumed_bootstrap() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF OLD.state='CONSUMED' THEN RAISE EXCEPTION 'Consumed bootstrap cannot be reopened'; END IF;
 RETURN NEW;
END;
$$;
CREATE TRIGGER baf_bootstrap_consumed_immutable BEFORE UPDATE ON baf_bootstrap_control
 FOR EACH ROW EXECUTE FUNCTION baf_preserve_consumed_bootstrap();
CREATE TRIGGER baf_bootstrap_no_delete BEFORE DELETE ON baf_bootstrap_control
 FOR EACH ROW EXECUTE FUNCTION baf_reject_evidence_mutation();
