-- Trusted deployment DBA, after V10 AND control-plane-role.sql. Safe to repeat.
BEGIN;
GRANT SELECT,INSERT ON public.baf_tenant,public.baf_organization,public.baf_authorization_guard,
 public.baf_control_command,public.baf_tenant_setup,public.baf_control_audit,public.baf_tenant_quota,public.baf_tenant_profile TO baf_control_owner;
GRANT SELECT,UPDATE ON public.baf_platform_guard,public.baf_authorization_guard TO baf_control_owner;
DO $$ DECLARE table_name text; BEGIN
 FOREACH table_name IN ARRAY ARRAY['baf_tenant','baf_tenant_profile','baf_tenant_quota','baf_platform_guard','baf_organization','baf_authorization_guard','baf_control_command','baf_tenant_setup','baf_control_audit'] LOOP
  EXECUTE format('DROP POLICY IF EXISTS baf_control_owner_scope ON public.%I',table_name);
  EXECUTE format('CREATE POLICY baf_control_owner_scope ON public.%I TO baf_control_owner USING (true) WITH CHECK (true)',table_name);
 END LOOP;
END $$;
GRANT CREATE ON SCHEMA public TO baf_control_owner;
ALTER FUNCTION public.baf_require_platform_actor(text,text) OWNER TO baf_control_owner;
ALTER FUNCTION public.baf_create_tenant_setup(text,text,uuid,jsonb) OWNER TO baf_control_owner;
ALTER FUNCTION public.baf_search_platform_tenants(text,text,text,text,timestamptz,uuid,integer) OWNER TO baf_control_owner;
ALTER FUNCTION public.baf_platform_tenant_detail(text,text,uuid) OWNER TO baf_control_owner;
REVOKE CREATE ON SCHEMA public FROM baf_control_owner;
ALTER FUNCTION public.baf_require_platform_actor(text,text) SECURITY DEFINER;
ALTER FUNCTION public.baf_create_tenant_setup(text,text,uuid,jsonb) SECURITY DEFINER;
ALTER FUNCTION public.baf_search_platform_tenants(text,text,text,text,timestamptz,uuid,integer) SECURITY DEFINER;
ALTER FUNCTION public.baf_platform_tenant_detail(text,text,uuid) SECURITY DEFINER;
REVOKE ALL ON FUNCTION public.baf_require_platform_actor(text,text),public.baf_create_tenant_setup(text,text,uuid,jsonb),
 public.baf_search_platform_tenants(text,text,text,text,timestamptz,uuid,integer),public.baf_platform_tenant_detail(text,text,uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.baf_create_tenant_setup(text,text,uuid,jsonb),
 public.baf_search_platform_tenants(text,text,text,text,timestamptz,uuid,integer),public.baf_platform_tenant_detail(text,text,uuid) TO baf_control_executor;
REVOKE ALL ON public.baf_tenant,public.baf_organization,public.baf_authorization_guard,public.baf_platform_guard,
 public.baf_control_command,public.baf_tenant_setup,public.baf_control_audit FROM baf_control_executor;
COMMIT;
