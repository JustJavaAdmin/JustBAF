-- Run after V9 as a trusted deployment DBA. Never run as the application runtime.
-- Fixed role names; no application login receives ownership, BYPASSRLS or table DML.
BEGIN;
DO $$ BEGIN
 IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname='baf_control_owner') THEN
   CREATE ROLE baf_control_owner NOLOGIN NOSUPERUSER NOBYPASSRLS NOINHERIT;
 END IF;
 IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname='baf_control_executor') THEN
   CREATE ROLE baf_control_executor NOLOGIN NOSUPERUSER NOBYPASSRLS;
 END IF;
 IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname IN ('baf_control_owner','baf_control_executor')
   AND (rolsuper OR rolbypassrls OR rolcanlogin OR rolcreatedb OR rolcreaterole)) THEN
   RAISE EXCEPTION 'Unsafe existing control-plane role attributes'; END IF;
END $$;
GRANT USAGE ON SCHEMA public TO baf_control_owner,baf_control_executor;
GRANT SELECT,UPDATE ON public.baf_bootstrap_control TO baf_control_owner;
GRANT SELECT,INSERT ON public.baf_platform_entitlement TO baf_control_owner;
GRANT SELECT,INSERT ON public.baf_administration_receipt TO baf_control_owner;
GRANT INSERT ON public.baf_administration_audit TO baf_control_owner;
-- Policy creation is idempotent and grants only the operations used by fixed functions.
DROP POLICY IF EXISTS baf_bootstrap_owner ON public.baf_bootstrap_control;
CREATE POLICY baf_bootstrap_owner ON public.baf_bootstrap_control TO baf_control_owner USING (true) WITH CHECK (true);
DROP POLICY IF EXISTS baf_platform_bootstrap_owner_read ON public.baf_platform_entitlement;
CREATE POLICY baf_platform_bootstrap_owner_read ON public.baf_platform_entitlement FOR SELECT TO baf_control_owner USING (true);
DROP POLICY IF EXISTS baf_platform_bootstrap_owner_insert ON public.baf_platform_entitlement;
CREATE POLICY baf_platform_bootstrap_owner_insert ON public.baf_platform_entitlement FOR INSERT TO baf_control_owner WITH CHECK (true);
DROP POLICY IF EXISTS baf_receipt_bootstrap_owner ON public.baf_administration_receipt;
CREATE POLICY baf_receipt_bootstrap_owner ON public.baf_administration_receipt TO baf_control_owner USING (true) WITH CHECK (true);
DROP POLICY IF EXISTS baf_audit_bootstrap_owner ON public.baf_administration_audit;
CREATE POLICY baf_audit_bootstrap_owner ON public.baf_administration_audit FOR INSERT TO baf_control_owner WITH CHECK (true);
-- PostgreSQL requires temporary schema CREATE to transfer ownership. Revoke immediately.
GRANT CREATE ON SCHEMA public TO baf_control_owner;
ALTER FUNCTION public.baf_bootstrap_readiness(text,text) OWNER TO baf_control_owner;
ALTER FUNCTION public.baf_consume_platform_bootstrap(text,text,uuid) OWNER TO baf_control_owner;
REVOKE CREATE ON SCHEMA public FROM baf_control_owner;
ALTER FUNCTION public.baf_bootstrap_readiness(text,text) SECURITY DEFINER;
ALTER FUNCTION public.baf_consume_platform_bootstrap(text,text,uuid) SECURITY DEFINER;
REVOKE ALL ON FUNCTION public.baf_bootstrap_readiness(text,text) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.baf_consume_platform_bootstrap(text,text,uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.baf_bootstrap_readiness(text,text),public.baf_consume_platform_bootstrap(text,text,uuid) TO baf_control_executor;
REVOKE ALL ON public.baf_bootstrap_control,public.baf_platform_entitlement,
 public.baf_administration_receipt,public.baf_administration_audit FROM baf_control_executor;
COMMIT;
-- Through secret management, create a dedicated non-owner LOGIN, then grant only
-- baf_control_executor to it. Never grant baf_control_owner to any application login.
-- Do not grant baf_control_executor to baf_runtime or its ordinary login.
