-- Run once as the deployment database administrator after platform/engine migration.
-- Create a separate LOGIN principal through your secret-management procedure, then
-- GRANT baf_runtime TO that principal. Never give it table ownership/BYPASSRLS.
CREATE ROLE baf_runtime NOLOGIN NOSUPERUSER NOBYPASSRLS;
GRANT USAGE ON SCHEMA public TO baf_runtime;
GRANT SELECT ON baf_tenant,baf_organization,baf_membership,baf_authority_grant,
    baf_authorization_guard,baf_process_release,baf_active_release,baf_request,
    baf_task_action TO baf_runtime;
GRANT INSERT,UPDATE ON baf_request TO baf_runtime;
GRANT UPDATE ON baf_authorization_guard TO baf_runtime;
GRANT INSERT,UPDATE ON baf_authority_grant TO baf_runtime;
GRANT SELECT ON baf_audit_event TO baf_runtime;
-- Administration access discovery is read-only; forced RLS restricts to issuer/subject.
GRANT SELECT ON baf_platform_entitlement,baf_tenant_administrator,baf_identity_state TO baf_runtime;
GRANT SELECT,INSERT ON baf_command_receipt TO baf_runtime;
GRANT INSERT ON baf_audit_event,baf_event_outbox,baf_task_action,baf_security_denial TO baf_runtime;
GRANT SELECT ON baf_module_permission,baf_object_schema,baf_form_version,baf_business_object,
    baf_object_revision,baf_object_participant,baf_package_draft,baf_package_version,baf_package_activation,
    baf_workflow_instance,baf_workflow_action,baf_workflow_participant TO baf_runtime;
GRANT INSERT ON baf_object_schema,baf_form_version,baf_business_object,baf_object_revision,
    baf_object_participant,baf_package_draft,baf_package_version,baf_package_activation,
    baf_workflow_instance,baf_workflow_action,baf_workflow_participant TO baf_runtime;
GRANT UPDATE ON baf_business_object,baf_package_draft,baf_package_activation,baf_workflow_instance TO baf_runtime;
-- Flowable must own schema upgrades through the migration role; runtime needs DML only.
DO $$
DECLARE engine_table record;
BEGIN
    FOR engine_table IN SELECT tablename FROM pg_tables
        WHERE schemaname='public' AND lower(tablename) LIKE 'act\_%' ESCAPE '\' LOOP
        EXECUTE format('GRANT SELECT,INSERT,UPDATE,DELETE ON TABLE public.%I TO baf_runtime',engine_table.tablename);
    END LOOP;
END;
$$;
