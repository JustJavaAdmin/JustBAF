-- Trusted DBA, after V11 and both preceding control-plane scripts. No passwords/logins are created.
BEGIN;
DO $$ BEGIN IF NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname='baf_identity_worker') THEN CREATE ROLE baf_identity_worker NOLOGIN NOSUPERUSER NOBYPASSRLS;END IF;
 IF EXISTS(SELECT 1 FROM pg_roles WHERE rolname='baf_identity_worker' AND (rolsuper OR rolbypassrls OR rolcanlogin OR rolcreatedb OR rolcreaterole)) THEN RAISE EXCEPTION 'Unsafe identity-worker role attributes';END IF;END $$;
GRANT USAGE ON SCHEMA public TO baf_identity_worker;
GRANT SELECT,INSERT,UPDATE ON baf_tenant,baf_organization,baf_membership,baf_tenant_administrator,baf_tenant_setup,
 baf_tenant_profile,baf_tenant_quota,baf_tenant_iam_binding,baf_tenant_invitation,baf_identity_operation,baf_identity_state,baf_access_assignment,baf_permission_source,baf_admin_approval TO baf_control_owner;
GRANT SELECT,UPDATE ON baf_authority_grant TO baf_control_owner;
GRANT SELECT,INSERT,UPDATE,DELETE ON baf_module_permission TO baf_control_owner;
GRANT SELECT,INSERT ON baf_identity_attempt,baf_control_command,baf_control_audit TO baf_control_owner;
GRANT SELECT,UPDATE ON baf_platform_guard,baf_authorization_guard TO baf_control_owner;
DO $$ DECLARE n text;BEGIN FOREACH n IN ARRAY ARRAY['baf_tenant','baf_tenant_profile','baf_authority_grant','baf_organization','baf_membership','baf_tenant_administrator','baf_tenant_setup','baf_tenant_quota','baf_tenant_iam_binding','baf_tenant_invitation','baf_identity_operation','baf_identity_state','baf_access_assignment','baf_permission_source','baf_admin_approval','baf_identity_attempt','baf_module_permission','baf_authorization_guard'] LOOP
 EXECUTE format('DROP POLICY IF EXISTS baf_onboarding_owner ON public.%I',n);
 EXECUTE format('CREATE POLICY baf_onboarding_owner ON public.%I TO baf_control_owner USING(true) WITH CHECK(true)',n);
 EXECUTE format('REVOKE ALL ON public.%I FROM baf_control_executor,baf_identity_worker',n);
 END LOOP;END $$;
GRANT CREATE ON SCHEMA public TO baf_control_owner;
DO $$ DECLARE f record;BEGIN FOR f IN SELECT p.oid::regprocedure signature FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname IN
 ('baf_onboarding_records','baf_desired_admin_group','baf_onboard_actor','baf_apply_bundle','baf_onboarding_command','baf_onboarding_snapshot','baf_my_invitations','baf_accept_invitation','baf_claim_identity_work','baf_identity_checkpoint','baf_fail_identity_work','baf_record_late_identity','baf_identity_reconcile_candidates','baf_record_identity_state') LOOP
 EXECUTE format('ALTER FUNCTION %s OWNER TO baf_control_owner',f.signature);EXECUTE format('ALTER FUNCTION %s SECURITY DEFINER',f.signature);EXECUTE format('REVOKE ALL ON FUNCTION %s FROM PUBLIC',f.signature);END LOOP;END $$;
REVOKE CREATE ON SCHEMA public FROM baf_control_owner;
GRANT EXECUTE ON FUNCTION baf_bundle_permissions(text) TO baf_control_owner;
GRANT EXECUTE ON FUNCTION baf_onboarding_command(text,text,boolean,uuid,uuid,bigint,text,jsonb),baf_onboarding_snapshot(text,text,boolean,uuid),baf_onboarding_records(text,text,boolean,uuid,text,text,uuid,integer),baf_my_invitations(text,text),baf_accept_invitation(text,text,uuid,uuid) TO baf_control_executor;
GRANT EXECUTE ON FUNCTION baf_claim_identity_work(),baf_identity_checkpoint(uuid,uuid,bigint,text,text,text,text),baf_fail_identity_work(uuid,uuid,bigint,text,boolean),baf_record_late_identity(uuid,text,text,text),baf_identity_reconcile_candidates(text),baf_record_identity_state(text,text,boolean) TO baf_identity_worker;
DO $$ BEGIN IF EXISTS(SELECT 1 FROM pg_roles WHERE rolname='baf_runtime') THEN GRANT SELECT ON baf_identity_state TO baf_runtime;END IF;END $$;
COMMIT;
