-- Legacy grant/quota backfills must see all existing tenant rows despite FORCE RLS.
DO $$ BEGIN IF NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname=current_user AND (rolsuper OR rolbypassrls)) THEN
 RAISE EXCEPTION 'V11 requires the approved migration DBA/BYPASSRLS identity for complete legacy backfill; never elevate the runtime login';END IF;END $$;
ALTER TABLE baf_tenant_setup DROP CONSTRAINT baf_tenant_setup_state_check;
ALTER TABLE baf_tenant_setup ADD CHECK(state IN ('WAITING_FOR_IDENTITY_PROVISIONING','INVITED','READY','ACTIVE'));
ALTER TABLE baf_control_command DROP CONSTRAINT baf_control_command_operation_check;
ALTER TABLE baf_control_command ADD CHECK(operation IN ('TENANT_SETUP_CREATE','TENANT_ADMINISTRATION'));
ALTER TABLE baf_control_command ADD COLUMN response jsonb;
ALTER TABLE baf_organization ADD COLUMN status varchar(16) NOT NULL DEFAULT 'ACTIVE' CHECK(status IN ('ACTIVE','INACTIVE'));
ALTER TABLE baf_organization ADD COLUMN revision bigint NOT NULL DEFAULT 0;
ALTER TABLE baf_membership ADD COLUMN revision bigint NOT NULL DEFAULT 0;
CREATE TABLE baf_identity_state (
 issuer varchar(512) NOT NULL,subject varchar(255) NOT NULL,state varchar(16) NOT NULL CHECK(state IN ('ACTIVE','DISABLED')),
 checked_at timestamptz NOT NULL DEFAULT now(),PRIMARY KEY(issuer,subject)
);
CREATE TABLE baf_tenant_quota (
 tenant_id uuid PRIMARY KEY REFERENCES baf_tenant(id),organizations integer NOT NULL DEFAULT 10 CHECK(organizations BETWEEN 1 AND 1000),
 memberships integer NOT NULL DEFAULT 100 CHECK(memberships BETWEEN 1 AND 100000),administrators integer NOT NULL DEFAULT 5 CHECK(administrators BETWEEN 1 AND 1000),
 configured boolean NOT NULL DEFAULT false,revision bigint NOT NULL DEFAULT 0
);
INSERT INTO baf_tenant_quota(tenant_id,organizations,memberships,administrators)
 SELECT t.id,least(1000,greatest(10,(SELECT count(*) FROM baf_organization o WHERE o.tenant_id=t.id))),
 least(100000,greatest(100,(SELECT count(*) FROM baf_membership m WHERE m.tenant_id=t.id AND m.status='ACTIVE'))),
 least(1000,greatest(5,(SELECT count(*) FROM baf_tenant_administrator a WHERE a.tenant_id=t.id AND a.status='ACTIVE'))) FROM baf_tenant t;
CREATE TABLE baf_tenant_profile(tenant_id uuid PRIMARY KEY REFERENCES baf_tenant(id),time_zone varchar(100) NOT NULL,currency char(3) NOT NULL,revision bigint NOT NULL DEFAULT 0);
INSERT INTO baf_tenant_profile(tenant_id,time_zone,currency) SELECT tenant_id,time_zone,currency FROM baf_tenant_setup;
CREATE FUNCTION baf_setup_profile() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog AS $$ BEGIN
 INSERT INTO public.baf_tenant_profile(tenant_id,time_zone,currency) VALUES(NEW.tenant_id,NEW.time_zone,NEW.currency);RETURN NEW;END $$;
CREATE TRIGGER baf_setup_profile AFTER INSERT ON baf_tenant_setup FOR EACH ROW EXECUTE FUNCTION baf_setup_profile();
CREATE TABLE baf_tenant_iam_binding(tenant_id uuid PRIMARY KEY REFERENCES baf_tenant(id),issuer varchar(512) NOT NULL,group_id varchar(255) NOT NULL);
CREATE TABLE baf_access_assignment (
 id uuid PRIMARY KEY,tenant_id uuid NOT NULL,organization_id uuid NOT NULL,membership_id uuid NOT NULL,bundle varchar(40) NOT NULL,
 state varchar(16) NOT NULL CHECK(state IN ('ACTIVE','REVOKED')),revision bigint NOT NULL DEFAULT 0,bundle_version integer NOT NULL DEFAULT 1 CHECK(bundle_version=1),
 FOREIGN KEY(tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),FOREIGN KEY(tenant_id,membership_id) REFERENCES baf_membership(tenant_id,id),UNIQUE(tenant_id,id)
);
CREATE TABLE baf_permission_source (
 tenant_id uuid NOT NULL,organization_id uuid NOT NULL,membership_id uuid NOT NULL,permission varchar(100) NOT NULL,
 source_id uuid NOT NULL,state varchar(16) NOT NULL DEFAULT 'ACTIVE' CHECK(state IN ('ACTIVE','REVOKED')),
 PRIMARY KEY(tenant_id,organization_id,membership_id,permission,source_id),
 FOREIGN KEY(tenant_id,membership_id) REFERENCES baf_membership(tenant_id,id),FOREIGN KEY(tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id)
);
INSERT INTO baf_permission_source(tenant_id,organization_id,membership_id,permission,source_id)
 SELECT tenant_id,organization_id,membership_id,permission,'00000000-0000-0000-0000-000000000000'::uuid FROM baf_module_permission;
CREATE TABLE baf_tenant_invitation (
 id uuid PRIMARY KEY,tenant_id uuid NOT NULL REFERENCES baf_tenant(id),organization_id uuid NOT NULL,name varchar(160) NOT NULL,email varchar(254) NOT NULL,
 administrator boolean NOT NULL,bundle varchar(40) NOT NULL,bundle_version integer NOT NULL DEFAULT 1 CHECK(bundle_version=1),initial boolean NOT NULL DEFAULT false,
 selected_subject varchar(255),bound_issuer varchar(512),bound_subject varchar(255),
 state varchar(24) NOT NULL CHECK(state IN ('APPROVAL_REQUIRED','PENDING','READY','ACCEPTED','REVOKED')),
 maker_issuer varchar(512) NOT NULL,maker_subject varchar(255) NOT NULL,approved_by varchar(800),
 expires_at timestamptz NOT NULL DEFAULT now()+interval '7 days',revision bigint NOT NULL DEFAULT 0,
 FOREIGN KEY(tenant_id,organization_id) REFERENCES baf_organization(tenant_id,id),UNIQUE(tenant_id,id)
);
CREATE UNIQUE INDEX baf_invitation_pending_contact ON baf_tenant_invitation(tenant_id,organization_id,lower(email)) WHERE state IN ('APPROVAL_REQUIRED','PENDING','READY');
CREATE TABLE baf_identity_operation (
 id uuid PRIMARY KEY,tenant_id uuid NOT NULL REFERENCES baf_tenant(id),invitation_id uuid,kind varchar(24) NOT NULL CHECK(kind IN ('PROVISION','REMOVE_GROUP','ENSURE_GROUP')),
 subject varchar(255),group_id varchar(255),issuer varchar(512),
 state varchar(32) NOT NULL DEFAULT 'PENDING' CHECK(state IN ('PENDING','RUNNING','RETRY_WAIT','RECONCILIATION_REQUIRED','SUCCEEDED','CANCELLED')),
 stage varchar(24) NOT NULL DEFAULT 'IDENTITY' CHECK(stage IN ('IDENTITY','EMAIL_PENDING','EMAIL_SENDING','DONE')),
 fence bigint NOT NULL DEFAULT 0,lease_token uuid,lease_until timestamptz,attempts integer NOT NULL DEFAULT 0,
 next_attempt_at timestamptz NOT NULL DEFAULT now(),last_code varchar(64),revision bigint NOT NULL DEFAULT 0,
 FOREIGN KEY(tenant_id,invitation_id) REFERENCES baf_tenant_invitation(tenant_id,id),UNIQUE(tenant_id,id)
);
CREATE UNIQUE INDEX baf_invitation_provision_operation ON baf_identity_operation(invitation_id) WHERE kind='PROVISION';
CREATE INDEX baf_identity_work_due ON baf_identity_operation(next_attempt_at,id) WHERE state IN ('PENDING','RETRY_WAIT','RUNNING');
CREATE TABLE baf_identity_attempt (
 id uuid PRIMARY KEY,tenant_id uuid NOT NULL,operation_id uuid NOT NULL,fence bigint NOT NULL,outcome varchar(64) NOT NULL,
 occurred_at timestamptz NOT NULL DEFAULT now(),FOREIGN KEY(tenant_id,operation_id) REFERENCES baf_identity_operation(tenant_id,id)
);
CREATE TRIGGER baf_identity_attempt_immutable BEFORE UPDATE OR DELETE ON baf_identity_attempt FOR EACH ROW EXECUTE FUNCTION baf_reject_evidence_mutation();
CREATE FUNCTION baf_onboard_new_tenant() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog AS $$ BEGIN
 INSERT INTO public.baf_tenant_quota(tenant_id) VALUES(NEW.id);RETURN NEW; END $$;
CREATE TRIGGER baf_onboard_new_tenant AFTER INSERT ON baf_tenant FOR EACH ROW EXECUTE FUNCTION baf_onboard_new_tenant();
CREATE FUNCTION baf_membership_keys_immutable() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
 IF (NEW.id,NEW.tenant_id,NEW.organization_id,NEW.issuer,NEW.subject) IS DISTINCT FROM (OLD.id,OLD.tenant_id,OLD.organization_id,OLD.issuer,OLD.subject) THEN
 RAISE EXCEPTION 'Membership identity is immutable';END IF;RETURN NEW;END $$;
CREATE TRIGGER baf_membership_keys_immutable BEFORE UPDATE ON baf_membership FOR EACH ROW EXECUTE FUNCTION baf_membership_keys_immutable();
CREATE FUNCTION baf_organization_guard() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog AS $$ BEGIN
 IF TG_OP='UPDATE' AND (NEW.id,NEW.tenant_id) IS DISTINCT FROM (OLD.id,OLD.tenant_id) THEN RAISE EXCEPTION 'Organization identity is immutable';END IF;
 PERFORM 1 FROM public.baf_authorization_guard WHERE tenant_id=NEW.tenant_id FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'Tenant guard required';END IF;RETURN NEW;END $$;
CREATE TRIGGER baf_organization_guard BEFORE INSERT OR UPDATE ON baf_organization FOR EACH ROW EXECUTE FUNCTION baf_organization_guard();
CREATE FUNCTION baf_bundle_permissions(p_bundle text) RETURNS text[] LANGUAGE sql IMMUTABLE SET search_path=pg_catalog AS $$
 SELECT CASE p_bundle WHEN 'REQUESTER' THEN ARRAY['service.initiate'] WHEN 'READER' THEN ARRAY['configuration.read']
 WHEN 'AUTHOR' THEN ARRAY['configuration.read','configuration.write'] WHEN 'TESTER' THEN ARRAY['configuration.read','release.test']
 WHEN 'RELEASE_APPROVER' THEN ARRAY['configuration.read','release.approve'] WHEN 'PUBLISHER' THEN ARRAY['configuration.read','release.publish']
 WHEN 'AUTHORITY_MANAGER' THEN ARRAY['authority.manage'] WHEN 'AUDITOR' THEN ARRAY['audit.read'] ELSE NULL END $$;
CREATE FUNCTION baf_onboard_actor(p_issuer text,p_subject text,p_platform boolean,p_tenant uuid) RETURNS void
 LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$ BEGIN
 IF p_platform THEN PERFORM public.baf_require_platform_actor(p_issuer,p_subject);
 ELSIF NOT EXISTS(SELECT 1 FROM public.baf_tenant_administrator a JOIN public.baf_tenant t ON t.id=a.tenant_id
 WHERE a.tenant_id=p_tenant AND a.issuer=p_issuer AND a.subject=p_subject AND a.status='ACTIVE' AND a.valid_from<=statement_timestamp()
 AND (a.valid_to IS NULL OR a.valid_to>statement_timestamp()) AND t.status IN ('ACTIVE','PROVISIONING','SUSPENDED')) THEN
 RAISE EXCEPTION 'Tenant administrator assignment required' USING ERRCODE='42501';END IF;
 IF EXISTS(SELECT 1 FROM public.baf_identity_state i WHERE i.issuer=p_issuer AND i.subject=p_subject AND i.state='DISABLED') THEN
 RAISE EXCEPTION 'Identity disabled' USING ERRCODE='42501';END IF;
 END $$;
CREATE FUNCTION baf_apply_bundle(p_tenant uuid,p_org uuid,p_member uuid,p_bundle text) RETURNS uuid
 LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$ DECLARE result uuid:=gen_random_uuid();perm text;BEGIN
 IF public.baf_bundle_permissions(p_bundle) IS NULL THEN RAISE EXCEPTION 'Unknown bundle' USING ERRCODE='22023';END IF;
 INSERT INTO public.baf_permission_source(tenant_id,organization_id,membership_id,permission,source_id)
 SELECT p.tenant_id,p.organization_id,p.membership_id,p.permission,'00000000-0000-0000-0000-000000000000'::uuid
 FROM public.baf_module_permission p WHERE p.tenant_id=p_tenant AND p.membership_id=p_member AND NOT EXISTS
 (SELECT 1 FROM public.baf_permission_source s WHERE s.tenant_id=p.tenant_id AND s.membership_id=p.membership_id AND s.permission=p.permission AND s.state='ACTIVE')
 ON CONFLICT(tenant_id,organization_id,membership_id,permission,source_id) DO UPDATE SET state='ACTIVE';
 INSERT INTO public.baf_access_assignment(id,tenant_id,organization_id,membership_id,bundle,state) VALUES(result,p_tenant,p_org,p_member,p_bundle,'ACTIVE');
 FOREACH perm IN ARRAY public.baf_bundle_permissions(p_bundle) LOOP
 INSERT INTO public.baf_permission_source(tenant_id,organization_id,membership_id,permission,source_id) VALUES(p_tenant,p_org,p_member,perm,result);
 INSERT INTO public.baf_module_permission(tenant_id,organization_id,membership_id,permission) VALUES(p_tenant,p_org,p_member,perm) ON CONFLICT DO NOTHING;
 END LOOP;RETURN result;END $$;

CREATE TABLE baf_admin_approval(id uuid PRIMARY KEY,tenant_id uuid NOT NULL REFERENCES baf_tenant(id),maker_issuer varchar(512) NOT NULL,
 maker_subject varchar(255) NOT NULL,payload jsonb NOT NULL,state varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(state IN ('PENDING','APPROVED','REJECTED')),UNIQUE(tenant_id,id));
CREATE FUNCTION baf_onboarding_command(p_issuer text,p_subject text,p_platform boolean,p_tenant uuid,p_command uuid,p_expected bigint,p_action text,p_payload jsonb)
 RETURNS jsonb LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$
 DECLARE t public.baf_tenant%ROWTYPE;q public.baf_tenant_quota%ROWTYPE;i public.baf_tenant_invitation%ROWTYPE;a public.baf_admin_approval%ROWTYPE;
 receipt public.baf_control_command%ROWTYPE;canonical jsonb;result uuid:=gen_random_uuid();org uuid;member uuid;bundle text;admin boolean;initial boolean:=false;
 selected text;allowed text[];reason text;needed bigint;response jsonb;pending bigint;assignment public.baf_access_assignment%ROWTYPE;
 BEGIN
 IF p_command IS NULL OR p_expected IS NULL OR p_payload IS NULL OR jsonb_typeof(p_payload)<>'object' THEN RAISE EXCEPTION 'Typed command required' USING ERRCODE='22023';END IF;
 allowed:=CASE p_action WHEN 'QUOTAS' THEN ARRAY['organizations','memberships','administrators','reason'] WHEN 'INITIAL_INVITE' THEN ARRAY['selectedSubject','reason']
 WHEN 'INVITE' THEN ARRAY['organizationId','name','email','administrator','bundle','selectedSubject','reason']
 WHEN 'APPROVE_INVITE' THEN ARRAY['invitationId','reason'] WHEN 'REVOKE_INVITE' THEN ARRAY['invitationId','reason']
 WHEN 'RESEND_INVITE' THEN ARRAY['invitationId','reason'] WHEN 'ACTIVATE' THEN ARRAY['reason']
 WHEN 'CREATE_ORGANIZATION' THEN ARRAY['code','name','reason'] WHEN 'ORGANIZATION_STATUS' THEN ARRAY['organizationId','status','reason']
 WHEN 'REVOKE_MEMBERSHIP' THEN ARRAY['membershipId','reason'] WHEN 'REVOKE_ADMINISTRATOR' THEN ARRAY['assignmentId','reason']
 WHEN 'REQUEST_ACCESS' THEN ARRAY['membershipId','bundle','reason'] WHEN 'APPROVE_ACCESS' THEN ARRAY['approvalId','reason']
 WHEN 'REJECT_ACCESS' THEN ARRAY['approvalId','reason'] WHEN 'REVOKE_ACCESS' THEN ARRAY['assignmentId','reason']
 WHEN 'RETRY_OPERATION' THEN ARRAY['operationId','reason'] WHEN 'TENANT_STATUS' THEN ARRAY['status','reason'] WHEN 'PROFILE' THEN ARRAY['name','timeZone','currency','reason'] WHEN 'OFFBOARD' THEN ARRAY['reason'] WHEN 'ARCHIVE' THEN ARRAY['retentionAcknowledged','reason'] ELSE NULL END;
 IF allowed IS NULL OR p_payload-allowed<>'{}'::jsonb OR length(btrim(coalesce(p_payload->>'reason',''))) NOT BETWEEN 1 AND 1000 THEN
 RAISE EXCEPTION 'Invalid action fields/reason' USING ERRCODE='22023';END IF;
 reason:=btrim(p_payload->>'reason');canonical:=jsonb_build_object('action',p_action,'expectedRevision',p_expected,'payload',p_payload);
 PERFORM 1 FROM public.baf_platform_guard WHERE singleton FOR UPDATE;
 PERFORM 1 FROM public.baf_authorization_guard WHERE tenant_id=p_tenant FOR UPDATE;
 PERFORM public.baf_onboard_actor(p_issuer,p_subject,p_platform,p_tenant);
 SELECT * INTO t FROM public.baf_tenant WHERE id=p_tenant;
 IF NOT FOUND THEN RAISE EXCEPTION 'Tenant unavailable' USING ERRCODE='P0002';END IF;
 SELECT * INTO receipt FROM public.baf_control_command c WHERE c.issuer=p_issuer AND c.subject=p_subject AND c.command_key=p_command;
 IF FOUND THEN IF receipt.operation<>'TENANT_ADMINISTRATION' OR receipt.result_id<>p_tenant OR receipt.payload<>canonical THEN
 RAISE EXCEPTION 'Command conflict' USING ERRCODE='55000';END IF;RETURN receipt.response;END IF;
 IF t.revision<>p_expected THEN RAISE EXCEPTION 'Tenant changed; refresh before submitting' USING ERRCODE='55000';END IF;
 IF t.status NOT IN ('PROVISIONING','ACTIVE') AND p_action NOT IN ('TENANT_STATUS','REVOKE_INVITE','REVOKE_MEMBERSHIP','REVOKE_ADMINISTRATOR','RETRY_OPERATION','ARCHIVE') THEN
 RAISE EXCEPTION 'Tenant not accepting administration writes' USING ERRCODE='55000';END IF;
 SELECT * INTO q FROM public.baf_tenant_quota WHERE tenant_id=p_tenant;
 CASE p_action
 WHEN 'QUOTAS' THEN
 IF NOT p_platform THEN RAISE EXCEPTION 'Platform capability required' USING ERRCODE='42501';END IF;
 IF NOT p_payload ?& ARRAY['organizations','memberships','administrators'] THEN RAISE EXCEPTION 'Quota values required' USING ERRCODE='22023';END IF;
 IF (p_payload->>'organizations')::integer NOT BETWEEN 1 AND 1000 OR (p_payload->>'memberships')::integer NOT BETWEEN 1 AND 100000 OR (p_payload->>'administrators')::integer NOT BETWEEN 1 AND 1000 THEN RAISE EXCEPTION 'Quota values outside supported range' USING ERRCODE='22023';END IF;
 SELECT count(*) INTO needed FROM public.baf_membership WHERE tenant_id=p_tenant AND status='ACTIVE';
 SELECT count(*) INTO pending FROM public.baf_tenant_invitation v WHERE v.tenant_id=p_tenant AND v.state IN ('APPROVAL_REQUIRED','PENDING','READY') AND v.expires_at>statement_timestamp()
 AND NOT EXISTS(SELECT 1 FROM public.baf_membership m WHERE m.tenant_id=v.tenant_id AND m.organization_id=v.organization_id AND m.issuer=coalesce(v.bound_issuer,p_issuer) AND m.subject=coalesce(v.bound_subject,v.selected_subject) AND m.status='ACTIVE');
 IF (p_payload->>'memberships')::integer<needed+pending OR (p_payload->>'organizations')::integer<(SELECT count(*) FROM public.baf_organization WHERE tenant_id=p_tenant AND status='ACTIVE')
 OR (p_payload->>'administrators')::integer<(SELECT count(*) FROM public.baf_tenant_administrator WHERE tenant_id=p_tenant AND status='ACTIVE')+
 (SELECT count(*) FROM public.baf_tenant_invitation WHERE tenant_id=p_tenant AND administrator AND state IN ('APPROVAL_REQUIRED','PENDING','READY') AND expires_at>statement_timestamp()) THEN
 RAISE EXCEPTION 'Quota is below active/reserved usage' USING ERRCODE='55000';END IF;
 UPDATE public.baf_tenant_quota SET organizations=(p_payload->>'organizations')::integer,memberships=(p_payload->>'memberships')::integer,
 administrators=(p_payload->>'administrators')::integer,configured=true,revision=revision+1 WHERE tenant_id=p_tenant;result:=p_tenant;
 WHEN 'INITIAL_INVITE','INVITE' THEN
 initial:=p_action='INITIAL_INVITE';
 IF initial THEN
 IF NOT p_platform OR t.status<>'PROVISIONING' OR EXISTS(SELECT 1 FROM public.baf_tenant_invitation prior WHERE prior.tenant_id=p_tenant AND prior.initial AND prior.state<>'REVOKED') THEN
 RAISE EXCEPTION 'Initial onboarding unavailable' USING ERRCODE='55000';END IF;
 SELECT jsonb_build_object('organizationId',s.organization_id,'name',s.administrator_name,'email',s.administrator_email,'administrator',true,'bundle','REQUESTER',
 'selectedSubject',p_payload->>'selectedSubject','reason',reason) INTO p_payload FROM public.baf_tenant_setup s WHERE s.tenant_id=p_tenant;
 ELSIF t.status<>'ACTIVE' THEN RAISE EXCEPTION 'Activate tenant before inviting staff' USING ERRCODE='55000';END IF;
 IF NOT q.configured THEN RAISE EXCEPTION 'Configure quotas first' USING ERRCODE='55000';END IF;
 org:=(p_payload->>'organizationId')::uuid;admin:=coalesce((p_payload->>'administrator')::boolean,false);bundle:=p_payload->>'bundle';selected:=nullif(btrim(p_payload->>'selectedSubject'),'');
 IF NOT EXISTS(SELECT 1 FROM public.baf_organization WHERE tenant_id=p_tenant AND id=org AND status='ACTIVE') OR public.baf_bundle_permissions(bundle) IS NULL
 OR length(btrim(coalesce(p_payload->>'name',''))) NOT BETWEEN 1 AND 160 OR length(coalesce(p_payload->>'email','')) NOT BETWEEN 3 AND 254
 OR (p_payload->>'email') !~ '^[^[:space:]@]+@[^[:space:]@]+[.][^[:space:]@]+$' OR length(coalesce(selected,''))>255 THEN
 RAISE EXCEPTION 'Invalid invitation' USING ERRCODE='22023';END IF;
 UPDATE public.baf_tenant_invitation SET state='REVOKED',revision=revision+1 WHERE tenant_id=p_tenant AND expires_at<=statement_timestamp() AND state IN ('APPROVAL_REQUIRED','PENDING','READY');
 SELECT count(*) INTO needed FROM public.baf_membership WHERE tenant_id=p_tenant AND status='ACTIVE';
 SELECT count(*) INTO pending FROM public.baf_tenant_invitation v WHERE v.tenant_id=p_tenant AND v.state IN ('APPROVAL_REQUIRED','PENDING','READY') AND v.expires_at>statement_timestamp()
 AND NOT EXISTS(SELECT 1 FROM public.baf_membership m WHERE m.tenant_id=v.tenant_id AND m.organization_id=v.organization_id AND m.subject=coalesce(v.bound_subject,v.selected_subject) AND m.issuer=coalesce(v.bound_issuer,p_issuer) AND m.status='ACTIVE');
 IF NOT EXISTS(SELECT 1 FROM public.baf_membership WHERE tenant_id=p_tenant AND organization_id=org AND issuer=p_issuer AND subject=selected AND status='ACTIVE') THEN needed:=needed+1;END IF;
 IF needed+pending>q.memberships OR (admin AND (SELECT count(*) FROM public.baf_tenant_administrator WHERE tenant_id=p_tenant AND status='ACTIVE')+
 (SELECT count(*) FROM public.baf_tenant_invitation WHERE tenant_id=p_tenant AND administrator AND state IN ('APPROVAL_REQUIRED','PENDING','READY') AND expires_at>statement_timestamp())+1>q.administrators) THEN
 RAISE EXCEPTION 'Invitation exceeds reserved capacity' USING ERRCODE='55000';END IF;
 INSERT INTO public.baf_tenant_invitation(id,tenant_id,organization_id,name,email,administrator,bundle,initial,selected_subject,state,maker_issuer,maker_subject,approved_by)
 VALUES(result,p_tenant,org,btrim(p_payload->>'name'),btrim(p_payload->>'email'),admin,bundle,initial,selected,
 CASE WHEN initial OR (NOT admin AND bundle IN ('REQUESTER','READER')) THEN 'PENDING' ELSE 'APPROVAL_REQUIRED' END,p_issuer,p_subject,
 CASE WHEN initial THEN 'Controlled initial platform approval: '||p_issuer||'/'||p_subject ELSE NULL END);
 IF initial OR (NOT admin AND bundle IN ('REQUESTER','READER')) THEN INSERT INTO public.baf_identity_operation(id,tenant_id,invitation_id,kind) VALUES(gen_random_uuid(),p_tenant,result,'PROVISION');END IF;
 WHEN 'APPROVE_INVITE','REVOKE_INVITE','RESEND_INVITE' THEN
 SELECT * INTO i FROM public.baf_tenant_invitation WHERE tenant_id=p_tenant AND id=(p_payload->>'invitationId')::uuid;
 IF NOT FOUND THEN RAISE EXCEPTION 'Invitation unavailable' USING ERRCODE='P0002';END IF;result:=i.id;
 IF p_action='APPROVE_INVITE' THEN
 IF i.state<>'APPROVAL_REQUIRED' OR i.expires_at<=statement_timestamp() OR (i.maker_issuer=p_issuer AND i.maker_subject=p_subject) THEN RAISE EXCEPTION 'Independent invitation approval required' USING ERRCODE='42501';END IF;
 UPDATE public.baf_tenant_invitation SET state='PENDING',approved_by=p_issuer||'/'||p_subject,revision=revision+1 WHERE id=i.id;
 INSERT INTO public.baf_identity_operation(id,tenant_id,invitation_id,kind) VALUES(gen_random_uuid(),p_tenant,i.id,'PROVISION');
 ELSIF p_action='REVOKE_INVITE' THEN
 IF i.state='ACCEPTED' THEN RAISE EXCEPTION 'Revoke membership/admin assignment instead' USING ERRCODE='55000';END IF;
 UPDATE public.baf_tenant_invitation SET state='REVOKED',revision=revision+1 WHERE id=i.id;
 UPDATE public.baf_identity_operation SET state='CANCELLED',fence=fence+1,lease_token=NULL,lease_until=NULL WHERE invitation_id=i.id AND state<>'SUCCEEDED';
 IF i.administrator AND i.bound_subject IS NOT NULL AND NOT EXISTS(SELECT 1 FROM public.baf_tenant_administrator WHERE tenant_id=p_tenant AND issuer=i.bound_issuer AND subject=i.bound_subject AND status='ACTIVE') THEN
 INSERT INTO public.baf_identity_operation(id,tenant_id,kind,subject,issuer,group_id) SELECT gen_random_uuid(),p_tenant,'REMOVE_GROUP',i.bound_subject,i.bound_issuer,b.group_id FROM public.baf_tenant_iam_binding b WHERE b.tenant_id=p_tenant;END IF;
 ELSE
 IF i.state NOT IN ('PENDING','READY') OR i.expires_at<=statement_timestamp() THEN RAISE EXCEPTION 'Invitation cannot be resent' USING ERRCODE='55000';END IF;
 UPDATE public.baf_identity_operation SET state='PENDING',stage=CASE WHEN subject IS NULL THEN 'IDENTITY' ELSE 'EMAIL_PENDING' END,fence=fence+1,
 lease_token=NULL,lease_until=NULL,next_attempt_at=statement_timestamp(),attempts=0,last_code=NULL,revision=revision+1 WHERE invitation_id=i.id;
 END IF;
 WHEN 'ACTIVATE' THEN
 IF NOT p_platform OR t.status<>'PROVISIONING' OR NOT q.configured OR NOT EXISTS
 (SELECT 1 FROM public.baf_tenant_invitation v JOIN public.baf_tenant_administrator ad ON ad.tenant_id=v.tenant_id AND ad.issuer=v.bound_issuer AND ad.subject=v.bound_subject
 JOIN public.baf_membership m ON m.tenant_id=v.tenant_id AND m.organization_id=v.organization_id AND m.issuer=v.bound_issuer AND m.subject=v.bound_subject
 JOIN public.baf_organization o ON o.tenant_id=v.tenant_id AND o.id=v.organization_id
 WHERE v.tenant_id=p_tenant AND v.initial AND v.state='ACCEPTED' AND ad.status='ACTIVE' AND m.status='ACTIVE' AND o.status='ACTIVE') THEN
 RAISE EXCEPTION 'Verified initial administrator, quotas and organization required' USING ERRCODE='55000';END IF;
 UPDATE public.baf_tenant SET status='ACTIVE' WHERE id=p_tenant;UPDATE public.baf_tenant_setup SET state='ACTIVE',revision=revision+1 WHERE tenant_id=p_tenant;result:=p_tenant;
 WHEN 'CREATE_ORGANIZATION' THEN
 IF t.status<>'ACTIVE' OR (SELECT count(*) FROM public.baf_organization WHERE tenant_id=p_tenant AND status='ACTIVE')>=q.organizations THEN RAISE EXCEPTION 'Organization capacity unavailable' USING ERRCODE='55000';END IF;
 IF coalesce(p_payload->>'code','') !~ '^[A-Za-z][A-Za-z0-9_-]{1,79}$' OR length(btrim(coalesce(p_payload->>'name',''))) NOT BETWEEN 1 AND 160 THEN RAISE EXCEPTION 'Invalid organization' USING ERRCODE='22023';END IF;
 INSERT INTO public.baf_organization(id,tenant_id,code,name) VALUES(result,p_tenant,upper(p_payload->>'code'),btrim(p_payload->>'name'));
 WHEN 'ORGANIZATION_STATUS' THEN
 org:=(p_payload->>'organizationId')::uuid;
 IF p_payload->>'status' NOT IN ('ACTIVE','INACTIVE') OR NOT EXISTS(SELECT 1 FROM public.baf_organization WHERE tenant_id=p_tenant AND id=org) THEN RAISE EXCEPTION 'Invalid organization state' USING ERRCODE='22023';END IF;
 IF p_payload->>'status'='ACTIVE' AND (SELECT count(*) FROM public.baf_organization WHERE tenant_id=p_tenant AND status='ACTIVE')>=q.organizations THEN RAISE EXCEPTION 'Organization quota reached' USING ERRCODE='55000';END IF;
 UPDATE public.baf_organization SET status=p_payload->>'status',revision=revision+1 WHERE tenant_id=p_tenant AND id=org;result:=org;
 WHEN 'REVOKE_MEMBERSHIP' THEN
 member:=(p_payload->>'membershipId')::uuid;
 IF NOT EXISTS(SELECT 1 FROM public.baf_membership WHERE tenant_id=p_tenant AND id=member) THEN RAISE EXCEPTION 'Membership unavailable' USING ERRCODE='P0002';END IF;
 UPDATE public.baf_membership SET status='REVOKED',revision=revision+1 WHERE tenant_id=p_tenant AND id=member;
 UPDATE public.baf_access_assignment SET state='REVOKED',revision=revision+1 WHERE tenant_id=p_tenant AND membership_id=member AND state='ACTIVE';
 UPDATE public.baf_permission_source SET state='REVOKED' WHERE tenant_id=p_tenant AND membership_id=member;
 DELETE FROM public.baf_module_permission WHERE tenant_id=p_tenant AND membership_id=member;
 UPDATE public.baf_authority_grant SET status='REVOKED',revision=revision+1,revoked_at=statement_timestamp(),revocation_reason=left('Membership revoked: '||reason,1000)
 WHERE tenant_id=p_tenant AND membership_id=member AND status='ACTIVE';result:=member;
 WHEN 'REVOKE_ADMINISTRATOR' THEN
 IF NOT EXISTS(SELECT 1 FROM public.baf_tenant_administrator WHERE tenant_id=p_tenant AND id=(p_payload->>'assignmentId')::uuid AND status='ACTIVE') THEN RAISE EXCEPTION 'Administrator unavailable' USING ERRCODE='P0002';END IF;
 IF (SELECT count(*) FROM public.baf_tenant_administrator WHERE tenant_id=p_tenant AND status='ACTIVE' AND valid_from<=statement_timestamp() AND (valid_to IS NULL OR valid_to>statement_timestamp()))<=1 THEN RAISE EXCEPTION 'Appoint and onboard a replacement administrator first' USING ERRCODE='55000';END IF;
 UPDATE public.baf_tenant_administrator SET status='REVOKED',revision=revision+1 WHERE tenant_id=p_tenant AND id=(p_payload->>'assignmentId')::uuid;
 INSERT INTO public.baf_identity_operation(id,tenant_id,kind,subject,issuer,group_id) SELECT gen_random_uuid(),p_tenant,'REMOVE_GROUP',ad.subject,ad.issuer,b.group_id
 FROM public.baf_tenant_administrator ad JOIN public.baf_tenant_iam_binding b ON b.tenant_id=ad.tenant_id WHERE ad.tenant_id=p_tenant AND ad.id=(p_payload->>'assignmentId')::uuid;result:=(p_payload->>'assignmentId')::uuid;
 WHEN 'REQUEST_ACCESS' THEN
 member:=(p_payload->>'membershipId')::uuid;bundle:=p_payload->>'bundle';
 IF public.baf_bundle_permissions(bundle) IS NULL OR NOT EXISTS(SELECT 1 FROM public.baf_membership WHERE tenant_id=p_tenant AND id=member AND status='ACTIVE') THEN RAISE EXCEPTION 'Invalid member/bundle' USING ERRCODE='22023';END IF;
 INSERT INTO public.baf_admin_approval(id,tenant_id,maker_issuer,maker_subject,payload) VALUES(result,p_tenant,p_issuer,p_subject,p_payload);
 WHEN 'APPROVE_ACCESS','REJECT_ACCESS' THEN
 SELECT * INTO a FROM public.baf_admin_approval WHERE tenant_id=p_tenant AND id=(p_payload->>'approvalId')::uuid;
 IF NOT FOUND OR a.state<>'PENDING' OR (a.maker_issuer=p_issuer AND a.maker_subject=p_subject) THEN RAISE EXCEPTION 'Independent access approval required' USING ERRCODE='42501';END IF;
 result:=a.id;
 IF p_action='APPROVE_ACCESS' THEN
 SELECT organization_id INTO org FROM public.baf_membership WHERE tenant_id=p_tenant AND id=(a.payload->>'membershipId')::uuid AND status='ACTIVE';
 IF org IS NULL THEN RAISE EXCEPTION 'Member no longer active' USING ERRCODE='55000';END IF;
 PERFORM public.baf_apply_bundle(p_tenant,org,(a.payload->>'membershipId')::uuid,a.payload->>'bundle');END IF;
 UPDATE public.baf_admin_approval SET state=CASE WHEN p_action='APPROVE_ACCESS' THEN 'APPROVED' ELSE 'REJECTED' END WHERE id=a.id;
 WHEN 'REVOKE_ACCESS' THEN
 SELECT * INTO assignment FROM public.baf_access_assignment WHERE tenant_id=p_tenant AND id=(p_payload->>'assignmentId')::uuid;
 IF NOT FOUND THEN RAISE EXCEPTION 'Access source unavailable' USING ERRCODE='P0002';END IF;
 UPDATE public.baf_access_assignment SET state='REVOKED',revision=revision+1 WHERE id=assignment.id;
 UPDATE public.baf_permission_source SET state='REVOKED' WHERE tenant_id=p_tenant AND source_id=assignment.id;
 DELETE FROM public.baf_module_permission p WHERE p.tenant_id=p_tenant AND p.membership_id=assignment.membership_id AND NOT EXISTS
 (SELECT 1 FROM public.baf_permission_source s WHERE s.tenant_id=p.tenant_id AND s.membership_id=p.membership_id AND s.permission=p.permission AND s.state='ACTIVE');result:=assignment.id;
 WHEN 'RETRY_OPERATION' THEN
 IF NOT EXISTS(SELECT 1 FROM public.baf_identity_operation WHERE tenant_id=p_tenant AND id=(p_payload->>'operationId')::uuid AND state IN ('RETRY_WAIT','RECONCILIATION_REQUIRED')) THEN RAISE EXCEPTION 'Operation not retryable' USING ERRCODE='55000';END IF;
 UPDATE public.baf_identity_operation SET state='PENDING',stage=CASE WHEN subject IS NULL THEN 'IDENTITY' ELSE 'EMAIL_PENDING' END,attempts=0,next_attempt_at=statement_timestamp(),last_code=NULL,
 fence=fence+1,lease_token=NULL,lease_until=NULL,revision=revision+1 WHERE tenant_id=p_tenant AND id=(p_payload->>'operationId')::uuid;result:=(p_payload->>'operationId')::uuid;
 WHEN 'PROFILE' THEN
 IF length(btrim(coalesce(p_payload->>'name',''))) NOT BETWEEN 1 AND 160 OR (p_payload->>'currency') !~ '^[A-Z]{3}$'
 OR NOT EXISTS(SELECT 1 FROM pg_timezone_names WHERE name=p_payload->>'timeZone') THEN RAISE EXCEPTION 'Invalid tenant profile' USING ERRCODE='22023';END IF;
 UPDATE public.baf_tenant SET name=btrim(p_payload->>'name') WHERE id=p_tenant;
 INSERT INTO public.baf_tenant_profile(tenant_id,time_zone,currency) VALUES(p_tenant,p_payload->>'timeZone',p_payload->>'currency') ON CONFLICT(tenant_id) DO UPDATE SET time_zone=EXCLUDED.time_zone,currency=EXCLUDED.currency,revision=public.baf_tenant_profile.revision+1;
 UPDATE public.baf_tenant_setup SET time_zone=p_payload->>'timeZone',currency=p_payload->>'currency',revision=revision+1 WHERE tenant_id=p_tenant;result:=p_tenant;
 WHEN 'OFFBOARD' THEN
 IF NOT p_platform OR t.status NOT IN ('ACTIVE','SUSPENDED','PROVISIONING') THEN RAISE EXCEPTION 'Platform offboarding authorization required' USING ERRCODE='42501';END IF;
 UPDATE public.baf_tenant SET status='OFFBOARDING' WHERE id=p_tenant;
 UPDATE public.baf_tenant_invitation SET state='REVOKED',revision=revision+1 WHERE tenant_id=p_tenant AND state<>'ACCEPTED';
 UPDATE public.baf_identity_operation SET state='CANCELLED',fence=fence+1,lease_token=NULL,lease_until=NULL WHERE tenant_id=p_tenant AND kind='PROVISION' AND state<>'SUCCEEDED';
 UPDATE public.baf_membership SET status='REVOKED',revision=revision+1 WHERE tenant_id=p_tenant AND status='ACTIVE';
 UPDATE public.baf_access_assignment SET state='REVOKED',revision=revision+1 WHERE tenant_id=p_tenant;
 UPDATE public.baf_permission_source SET state='REVOKED' WHERE tenant_id=p_tenant;
 DELETE FROM public.baf_module_permission WHERE tenant_id=p_tenant;
 UPDATE public.baf_authority_grant SET status='REVOKED',revision=revision+1,revoked_at=statement_timestamp(),revocation_reason=left('Tenant offboarded: '||reason,1000) WHERE tenant_id=p_tenant AND status='ACTIVE';
 INSERT INTO public.baf_identity_operation(id,tenant_id,kind,subject,issuer,group_id) SELECT gen_random_uuid(),p_tenant,'REMOVE_GROUP',admin_row.subject,admin_row.issuer,b.group_id
 FROM public.baf_tenant_administrator admin_row JOIN public.baf_tenant_iam_binding b ON b.tenant_id=admin_row.tenant_id WHERE admin_row.tenant_id=p_tenant AND admin_row.status='ACTIVE';
 UPDATE public.baf_tenant_administrator SET status='REVOKED',revision=revision+1 WHERE tenant_id=p_tenant;result:=p_tenant;
 WHEN 'ARCHIVE' THEN
 IF NOT p_platform OR t.status<>'OFFBOARDING' OR coalesce((p_payload->>'retentionAcknowledged')::boolean,false)=false
 OR EXISTS(SELECT 1 FROM public.baf_identity_operation WHERE tenant_id=p_tenant AND state NOT IN ('SUCCEEDED','CANCELLED')) THEN RAISE EXCEPTION 'Complete IAM cleanup and acknowledge retained evidence/running work before archive' USING ERRCODE='55000';END IF;
 UPDATE public.baf_tenant SET status='ARCHIVED' WHERE id=p_tenant;result:=p_tenant;
 WHEN 'TENANT_STATUS' THEN
 IF NOT p_platform OR NOT ((t.status='ACTIVE' AND p_payload->>'status'='SUSPENDED') OR (t.status='SUSPENDED' AND p_payload->>'status'='ACTIVE')) THEN RAISE EXCEPTION 'Invalid platform lifecycle transition' USING ERRCODE='42501';END IF;
 UPDATE public.baf_tenant SET status=p_payload->>'status' WHERE id=p_tenant;result:=p_tenant;
 END CASE;
 UPDATE public.baf_tenant SET revision=revision+1 WHERE id=p_tenant;
 response:=jsonb_build_object('resourceId',result,'tenantId',p_tenant,'revision',t.revision+1);
 INSERT INTO public.baf_control_command(issuer,subject,command_key,operation,payload,result_id,response) VALUES(p_issuer,p_subject,p_command,'TENANT_ADMINISTRATION',canonical,p_tenant,response);
 INSERT INTO public.baf_control_audit(id,tenant_id,issuer,subject,command_key,action,resource_id,reason) VALUES(gen_random_uuid(),p_tenant,p_issuer,p_subject,p_command,p_action,result,reason);
 RETURN response;
 END $$;

CREATE FUNCTION baf_onboarding_snapshot(p_issuer text,p_subject text,p_platform boolean,p_tenant uuid) RETURNS jsonb
 LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$ DECLARE result jsonb;BEGIN
 PERFORM public.baf_onboard_actor(p_issuer,p_subject,p_platform,p_tenant);
 SELECT jsonb_build_object('tenant',to_jsonb(t),'profile',(SELECT to_jsonb(p) FROM public.baf_tenant_profile p WHERE p.tenant_id=t.id),'setup',(SELECT to_jsonb(s) FROM public.baf_tenant_setup s WHERE s.tenant_id=t.id),'quotas',(SELECT to_jsonb(q) FROM public.baf_tenant_quota q WHERE q.tenant_id=t.id),
 'binding',(SELECT to_jsonb(b) FROM public.baf_tenant_iam_binding b WHERE b.tenant_id=t.id),
 'organizations',coalesce((SELECT jsonb_agg(to_jsonb(o) ORDER BY o.name) FROM public.baf_organization o WHERE o.tenant_id=t.id),'[]'::jsonb),
 'memberships',coalesce((SELECT jsonb_agg(to_jsonb(m) ORDER BY m.display_name) FROM (SELECT * FROM public.baf_membership WHERE tenant_id=t.id ORDER BY display_name,id LIMIT 201) m),'[]'::jsonb),
 'administrators',coalesce((SELECT jsonb_agg(to_jsonb(a)||jsonb_build_object('display_name',coalesce((SELECT m.display_name FROM public.baf_membership m WHERE m.tenant_id=a.tenant_id AND m.issuer=a.issuer AND m.subject=a.subject ORDER BY m.id LIMIT 1),a.subject))) FROM (SELECT * FROM public.baf_tenant_administrator WHERE tenant_id=t.id ORDER BY id DESC LIMIT 201) a),'[]'::jsonb),
 'invitations',coalesce((SELECT jsonb_agg(to_jsonb(v)) FROM (SELECT * FROM public.baf_tenant_invitation WHERE tenant_id=t.id ORDER BY expires_at DESC,id LIMIT 201) v),'[]'::jsonb),
 'operations',coalesce((SELECT jsonb_agg(to_jsonb(op)-'lease_token') FROM (SELECT * FROM public.baf_identity_operation WHERE tenant_id=t.id ORDER BY next_attempt_at DESC,id LIMIT 201) op),'[]'::jsonb),
 'approvals',coalesce((SELECT jsonb_agg(to_jsonb(a)) FROM (SELECT * FROM public.baf_admin_approval WHERE tenant_id=t.id AND state='PENDING' ORDER BY id DESC LIMIT 201) a),'[]'::jsonb),
 'access',coalesce((SELECT jsonb_agg(to_jsonb(a)||jsonb_build_object('display_name',(SELECT m.display_name FROM public.baf_membership m WHERE m.tenant_id=a.tenant_id AND m.id=a.membership_id))) FROM (SELECT * FROM public.baf_access_assignment WHERE tenant_id=t.id AND state='ACTIVE' ORDER BY id DESC LIMIT 201) a),'[]'::jsonb),
 'attempts',coalesce((SELECT jsonb_agg(to_jsonb(x)) FROM (SELECT * FROM public.baf_identity_attempt WHERE tenant_id=t.id ORDER BY occurred_at DESC,id DESC LIMIT 201) x),'[]'::jsonb),
 'operationHealth',jsonb_build_object('pending',(SELECT count(*) FROM public.baf_identity_operation WHERE tenant_id=t.id AND state IN ('PENDING','RETRY_WAIT','RUNNING')),'manualReview',(SELECT count(*) FROM public.baf_identity_operation WHERE tenant_id=t.id AND state='RECONCILIATION_REQUIRED')),
 'audit',coalesce((SELECT jsonb_agg(to_jsonb(e)) FROM (SELECT * FROM public.baf_control_audit WHERE tenant_id=t.id ORDER BY occurred_at DESC,id DESC LIMIT 100) e),'[]'::jsonb))
 INTO result FROM public.baf_tenant t WHERE t.id=p_tenant;
 IF result IS NULL THEN RAISE EXCEPTION 'Tenant unavailable' USING ERRCODE='P0002';END IF;RETURN result;END $$;
CREATE FUNCTION baf_my_invitations(p_issuer text,p_subject text) RETURNS jsonb LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$ BEGIN
 RETURN coalesce((SELECT jsonb_agg(jsonb_build_object('id',v.id,'tenantId',v.tenant_id,'tenant',t.name,'organization',o.name,'email',v.email,'administrator',v.administrator,'state',v.state,'expiresAt',v.expires_at,'revision',v.revision,
 'groupId',b.group_id)) FROM public.baf_tenant_invitation v JOIN public.baf_tenant t ON t.id=v.tenant_id
 JOIN public.baf_organization o ON o.tenant_id=v.tenant_id AND o.id=v.organization_id LEFT JOIN public.baf_tenant_iam_binding b ON b.tenant_id=v.tenant_id
 WHERE v.bound_issuer=p_issuer AND v.bound_subject=p_subject AND v.state IN ('READY','ACCEPTED') AND (v.state='ACCEPTED' OR v.expires_at>statement_timestamp())), '[]'::jsonb);END $$;
CREATE FUNCTION baf_accept_invitation(p_issuer text,p_subject text,p_invitation uuid,p_command uuid) RETURNS jsonb
 LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$ DECLARE v public.baf_tenant_invitation%ROWTYPE;t public.baf_tenant%ROWTYPE;q public.baf_tenant_quota%ROWTYPE;member uuid;result jsonb;old public.baf_control_command%ROWTYPE;BEGIN
 SELECT * INTO v FROM public.baf_tenant_invitation WHERE id=p_invitation AND bound_issuer=p_issuer AND bound_subject=p_subject;
 IF NOT FOUND OR p_command IS NULL THEN RAISE EXCEPTION 'Invitation unavailable' USING ERRCODE='42501';END IF;
 PERFORM 1 FROM public.baf_platform_guard WHERE singleton FOR UPDATE;PERFORM 1 FROM public.baf_authorization_guard WHERE tenant_id=v.tenant_id FOR UPDATE;
 SELECT * INTO v FROM public.baf_tenant_invitation WHERE id=p_invitation;
 SELECT * INTO t FROM public.baf_tenant WHERE id=v.tenant_id;SELECT * INTO q FROM public.baf_tenant_quota WHERE tenant_id=v.tenant_id;
 SELECT * INTO old FROM public.baf_control_command c WHERE c.issuer=p_issuer AND c.subject=p_subject AND c.command_key=p_command;
 IF FOUND THEN IF old.operation<>'TENANT_ADMINISTRATION' OR old.payload<>jsonb_build_object('acceptInvitation',v.id) THEN RAISE EXCEPTION 'Command conflict' USING ERRCODE='55000';END IF;
 IF v.state<>'ACCEPTED' OR NOT EXISTS(SELECT 1 FROM public.baf_membership WHERE tenant_id=v.tenant_id AND organization_id=v.organization_id AND issuer=p_issuer AND subject=p_subject AND status='ACTIVE') THEN RAISE EXCEPTION 'Accepted access revoked' USING ERRCODE='42501';END IF;RETURN old.response;END IF;
 IF v.state<>'READY' OR v.expires_at<=clock_timestamp() OR t.status NOT IN ('PROVISIONING','ACTIVE') OR NOT q.configured
 OR (t.status='PROVISIONING' AND NOT v.initial) OR NOT EXISTS(SELECT 1 FROM public.baf_organization WHERE tenant_id=v.tenant_id AND id=v.organization_id AND status='ACTIVE') THEN RAISE EXCEPTION 'Invitation is no longer ready' USING ERRCODE='55000';END IF;
 SELECT id INTO member FROM public.baf_membership WHERE tenant_id=v.tenant_id AND organization_id=v.organization_id AND issuer=p_issuer AND subject=p_subject;
 IF NOT EXISTS(SELECT 1 FROM public.baf_membership WHERE id=member AND status='ACTIVE') AND (SELECT count(*) FROM public.baf_membership WHERE tenant_id=v.tenant_id AND status='ACTIVE')>=q.memberships THEN RAISE EXCEPTION 'Membership quota exhausted' USING ERRCODE='55000';END IF;
 IF v.administrator AND NOT EXISTS(SELECT 1 FROM public.baf_tenant_administrator WHERE tenant_id=v.tenant_id AND issuer=p_issuer AND subject=p_subject AND status='ACTIVE')
 AND (SELECT count(*) FROM public.baf_tenant_administrator WHERE tenant_id=v.tenant_id AND status='ACTIVE')>=q.administrators THEN RAISE EXCEPTION 'Administrator quota exhausted' USING ERRCODE='55000';END IF;
 INSERT INTO public.baf_identity_state(issuer,subject,state) VALUES(p_issuer,p_subject,'ACTIVE') ON CONFLICT(issuer,subject) DO UPDATE SET state='ACTIVE',checked_at=statement_timestamp();
 IF member IS NULL THEN member:=gen_random_uuid();INSERT INTO public.baf_membership(id,tenant_id,organization_id,issuer,subject,display_name,status) VALUES(member,v.tenant_id,v.organization_id,p_issuer,p_subject,v.name,'ACTIVE');
 ELSE UPDATE public.baf_membership SET status='ACTIVE',revision=revision+1 WHERE id=member;END IF;
 PERFORM public.baf_apply_bundle(v.tenant_id,v.organization_id,member,v.bundle);
 IF v.administrator THEN INSERT INTO public.baf_tenant_administrator(id,tenant_id,issuer,subject,status,provenance) VALUES(gen_random_uuid(),v.tenant_id,p_issuer,p_subject,'ACTIVE','Accepted approved invitation '||v.id)
 ON CONFLICT(tenant_id,issuer,subject) DO UPDATE SET status='ACTIVE',revision=public.baf_tenant_administrator.revision+1,valid_from=statement_timestamp(),valid_to=NULL,provenance=EXCLUDED.provenance;END IF;
 UPDATE public.baf_tenant_invitation SET state='ACCEPTED',revision=revision+1 WHERE id=v.id;
 IF v.initial THEN UPDATE public.baf_tenant_setup SET state='READY',revision=revision+1 WHERE tenant_id=v.tenant_id;END IF;
 UPDATE public.baf_tenant SET revision=revision+1 WHERE id=v.tenant_id;
 result:=jsonb_build_object('tenantId',v.tenant_id,'membershipId',member,'state','ACCEPTED');
 INSERT INTO public.baf_control_command(issuer,subject,command_key,operation,payload,result_id,response) VALUES(p_issuer,p_subject,p_command,'TENANT_ADMINISTRATION',jsonb_build_object('acceptInvitation',v.id),v.tenant_id,result);
 INSERT INTO public.baf_control_audit(id,tenant_id,issuer,subject,command_key,action,resource_id,reason) VALUES(gen_random_uuid(),v.tenant_id,p_issuer,p_subject,p_command,'INVITATION_ACCEPTED',v.id,'Verified identity onboarding completed');RETURN result;END $$;
CREATE FUNCTION baf_desired_admin_group(p_tenant uuid,p_issuer text,p_subject text) RETURNS boolean LANGUAGE sql SECURITY INVOKER SET search_path=pg_catalog AS $$
 SELECT EXISTS(SELECT 1 FROM public.baf_tenant_administrator WHERE tenant_id=p_tenant AND issuer=p_issuer AND subject=p_subject AND status='ACTIVE')
 OR EXISTS(SELECT 1 FROM public.baf_tenant_invitation WHERE tenant_id=p_tenant AND bound_issuer=p_issuer AND bound_subject=p_subject AND administrator AND state IN ('PENDING','READY') AND expires_at>statement_timestamp()) $$;
CREATE FUNCTION baf_claim_identity_work() RETURNS jsonb LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$
 DECLARE op public.baf_identity_operation%ROWTYPE;v public.baf_tenant_invitation%ROWTYPE;BEGIN
 -- A lost email response is uncertain: never resend automatically after an expired lease.
 UPDATE public.baf_identity_operation SET state='RECONCILIATION_REQUIRED',lease_token=NULL,lease_until=NULL,last_code='EMAIL_OUTCOME_UNCERTAIN',revision=revision+1
 WHERE state='RUNNING' AND lease_until<statement_timestamp() AND stage='EMAIL_SENDING';
 SELECT * INTO op FROM public.baf_identity_operation WHERE (state IN ('PENDING','RETRY_WAIT') AND next_attempt_at<=statement_timestamp())
 OR (state='RUNNING' AND lease_until<statement_timestamp() AND stage<>'EMAIL_SENDING') ORDER BY next_attempt_at,id LIMIT 1 FOR UPDATE SKIP LOCKED;
 IF NOT FOUND THEN RETURN NULL;END IF;
 IF op.kind='PROVISION' THEN SELECT * INTO v FROM public.baf_tenant_invitation WHERE id=op.invitation_id;
 IF v.state NOT IN ('PENDING','READY') OR v.expires_at<=statement_timestamp() OR NOT EXISTS(SELECT 1 FROM public.baf_tenant WHERE id=op.tenant_id AND status IN ('PROVISIONING','ACTIVE')) THEN
 UPDATE public.baf_identity_operation SET state='CANCELLED',fence=fence+1,lease_token=NULL,lease_until=NULL WHERE id=op.id;RETURN NULL;END IF;
 ELSE IF (op.kind='REMOVE_GROUP' AND public.baf_desired_admin_group(op.tenant_id,op.issuer,op.subject)) OR (op.kind='ENSURE_GROUP' AND NOT public.baf_desired_admin_group(op.tenant_id,op.issuer,op.subject)) THEN
 UPDATE public.baf_identity_operation SET state='CANCELLED' WHERE id=op.id;RETURN NULL;END IF;END IF;
 UPDATE public.baf_identity_operation SET state='RUNNING',fence=fence+1,lease_token=gen_random_uuid(),lease_until=statement_timestamp()+interval '5 minutes',attempts=attempts+1,revision=revision+1 WHERE id=op.id RETURNING * INTO op;
 INSERT INTO public.baf_identity_attempt(id,tenant_id,operation_id,fence,outcome) VALUES(gen_random_uuid(),op.tenant_id,op.id,op.fence,'CLAIMED');
 RETURN to_jsonb(op)||jsonb_build_object('invitation',to_jsonb(v));END $$;
CREATE FUNCTION baf_identity_checkpoint(p_operation uuid,p_token uuid,p_fence bigint,p_issuer text,p_subject text,p_group text,p_step text) RETURNS boolean
 LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$ DECLARE op public.baf_identity_operation%ROWTYPE;BEGIN
 SELECT * INTO op FROM public.baf_identity_operation WHERE id=p_operation;
 IF NOT FOUND THEN RETURN false;END IF;
 PERFORM 1 FROM public.baf_platform_guard WHERE singleton FOR UPDATE;PERFORM 1 FROM public.baf_authorization_guard WHERE tenant_id=op.tenant_id FOR UPDATE;
 SELECT * INTO op FROM public.baf_identity_operation WHERE id=p_operation FOR UPDATE;
 IF op.state<>'RUNNING' OR op.lease_token IS DISTINCT FROM p_token OR op.fence<>p_fence OR op.lease_until<=statement_timestamp() THEN RETURN false;END IF;
 IF op.kind='PROVISION' AND NOT EXISTS(SELECT 1 FROM public.baf_tenant_invitation v JOIN public.baf_tenant t ON t.id=v.tenant_id WHERE v.id=op.invitation_id AND v.state IN ('PENDING','READY') AND v.expires_at>statement_timestamp() AND t.status IN ('PROVISIONING','ACTIVE')) THEN RETURN false;END IF;
 IF p_step='BOUND' THEN
 IF length(coalesce(p_issuer,'')) NOT BETWEEN 1 AND 512 OR length(coalesce(p_subject,'')) NOT BETWEEN 1 AND 255 THEN RAISE EXCEPTION 'Verified identity binding required' USING ERRCODE='22023';END IF;
 UPDATE public.baf_identity_operation SET issuer=p_issuer,subject=p_subject,group_id=p_group,stage='EMAIL_PENDING',revision=revision+1 WHERE id=op.id;
 UPDATE public.baf_tenant_invitation SET bound_issuer=p_issuer,bound_subject=p_subject,revision=revision+1 WHERE id=op.invitation_id;
 IF p_group IS NOT NULL THEN
 INSERT INTO public.baf_tenant_iam_binding(tenant_id,issuer,group_id) VALUES(op.tenant_id,p_issuer,p_group) ON CONFLICT(tenant_id) DO UPDATE SET group_id=EXCLUDED.group_id WHERE public.baf_tenant_iam_binding.issuer=EXCLUDED.issuer AND public.baf_tenant_iam_binding.group_id=EXCLUDED.group_id;
 IF NOT FOUND THEN RAISE EXCEPTION 'Tenant IAM binding drift' USING ERRCODE='55000';END IF;END IF;
 ELSIF p_step='ALLOW_REMOVE' THEN
 IF op.kind<>'REMOVE_GROUP' OR public.baf_desired_admin_group(op.tenant_id,op.issuer,op.subject) THEN RETURN false;END IF;
 ELSIF p_step='ALLOW_ENSURE' THEN
 IF op.kind<>'ENSURE_GROUP' OR NOT public.baf_desired_admin_group(op.tenant_id,op.issuer,op.subject) THEN RETURN false;END IF;
 ELSIF p_step='EMAIL_SENDING' THEN
 IF op.stage<>'EMAIL_PENDING' THEN RETURN false;END IF;UPDATE public.baf_identity_operation SET stage='EMAIL_SENDING',revision=revision+1 WHERE id=op.id;
 ELSIF p_step='DONE' THEN
 UPDATE public.baf_identity_operation SET stage='DONE',state='SUCCEEDED',lease_token=NULL,lease_until=NULL,last_code=CASE WHEN op.kind='PROVISION' THEN 'ACTION_EMAIL_REQUEST_ACCEPTED' ELSE 'GROUP_MEMBERSHIP_RECONCILED' END,revision=revision+1 WHERE id=op.id;
 UPDATE public.baf_tenant_invitation SET state='READY',revision=revision+1 WHERE id=op.invitation_id AND state='PENDING';
 IF (op.kind='REMOVE_GROUP' AND public.baf_desired_admin_group(op.tenant_id,op.issuer,op.subject)) OR (op.kind='ENSURE_GROUP' AND NOT public.baf_desired_admin_group(op.tenant_id,op.issuer,op.subject)) THEN
 INSERT INTO public.baf_identity_operation(id,tenant_id,kind,issuer,subject,group_id) VALUES(gen_random_uuid(),op.tenant_id,CASE WHEN op.kind='REMOVE_GROUP' THEN 'ENSURE_GROUP' ELSE 'REMOVE_GROUP' END,op.issuer,op.subject,op.group_id);END IF;
 IF op.kind='PROVISION' THEN UPDATE public.baf_tenant_setup SET state='INVITED',revision=revision+1 WHERE tenant_id=op.tenant_id AND state='WAITING_FOR_IDENTITY_PROVISIONING';END IF;
 INSERT INTO public.baf_identity_attempt(id,tenant_id,operation_id,fence,outcome) VALUES(gen_random_uuid(),op.tenant_id,op.id,op.fence,'SUCCEEDED');
 ELSE RAISE EXCEPTION 'Invalid checkpoint' USING ERRCODE='22023';END IF;RETURN true;END $$;
CREATE FUNCTION baf_fail_identity_work(p_operation uuid,p_token uuid,p_fence bigint,p_code text,p_uncertain boolean) RETURNS void
 LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$ DECLARE op public.baf_identity_operation%ROWTYPE;BEGIN
 SELECT * INTO op FROM public.baf_identity_operation WHERE id=p_operation FOR UPDATE;
 IF NOT FOUND OR op.state<>'RUNNING' OR op.lease_token IS DISTINCT FROM p_token OR op.fence<>p_fence THEN RETURN;END IF;
 UPDATE public.baf_identity_operation SET state=CASE WHEN p_uncertain OR op.stage='EMAIL_SENDING' OR op.attempts>=8 THEN 'RECONCILIATION_REQUIRED' ELSE 'RETRY_WAIT' END,
 next_attempt_at=statement_timestamp()+least(3600,30*power(2,least(op.attempts,7)))::integer*interval '1 second',last_code=left(p_code,64),lease_token=NULL,lease_until=NULL,revision=revision+1 WHERE id=op.id;
 INSERT INTO public.baf_identity_attempt(id,tenant_id,operation_id,fence,outcome) VALUES(gen_random_uuid(),op.tenant_id,op.id,op.fence,left(p_code,64));END $$;
DO $$ DECLARE n text;BEGIN FOREACH n IN ARRAY ARRAY['baf_tenant_profile','baf_identity_state','baf_tenant_quota','baf_tenant_iam_binding','baf_access_assignment','baf_permission_source','baf_tenant_invitation','baf_identity_operation','baf_identity_attempt','baf_admin_approval'] LOOP
 EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY',n);EXECUTE format('ALTER TABLE public.%I FORCE ROW LEVEL SECURITY',n);EXECUTE format('REVOKE ALL ON public.%I FROM PUBLIC',n);END LOOP;END $$;
CREATE POLICY baf_identity_self_read ON baf_identity_state FOR SELECT USING(issuer=current_setting('baf.issuer',true) AND subject=current_setting('baf.subject',true) OR EXISTS
 (SELECT 1 FROM baf_membership m WHERE m.issuer=baf_identity_state.issuer AND m.subject=baf_identity_state.subject AND m.tenant_id=nullif(current_setting('baf.tenant_id',true),'')::uuid));
REVOKE ALL ON FUNCTION baf_bundle_permissions(text),baf_onboard_actor(text,text,boolean,uuid),baf_apply_bundle(uuid,uuid,uuid,text),
 baf_onboarding_command(text,text,boolean,uuid,uuid,bigint,text,jsonb),baf_onboarding_snapshot(text,text,boolean,uuid),baf_my_invitations(text,text),baf_accept_invitation(text,text,uuid,uuid),
 baf_claim_identity_work(),baf_identity_checkpoint(uuid,uuid,bigint,text,text,text,text),baf_fail_identity_work(uuid,uuid,bigint,text,boolean) FROM PUBLIC;

CREATE FUNCTION baf_record_late_identity(p_operation uuid,p_issuer text,p_subject text,p_group text) RETURNS void
 LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$ DECLARE op public.baf_identity_operation%ROWTYPE;BEGIN
 SELECT * INTO op FROM public.baf_identity_operation WHERE id=p_operation;
 IF NOT FOUND THEN RETURN;END IF;
 PERFORM 1 FROM public.baf_platform_guard WHERE singleton FOR UPDATE;PERFORM 1 FROM public.baf_authorization_guard WHERE tenant_id=op.tenant_id FOR UPDATE;
 IF EXISTS(SELECT 1 FROM public.baf_tenant_invitation WHERE id=op.invitation_id AND (state='REVOKED' OR expires_at<=statement_timestamp()))
 AND p_group IS NOT NULL AND NOT EXISTS(SELECT 1 FROM public.baf_tenant_administrator WHERE tenant_id=op.tenant_id AND issuer=p_issuer AND subject=p_subject AND status='ACTIVE') THEN
 INSERT INTO public.baf_identity_operation(id,tenant_id,kind,issuer,subject,group_id) VALUES(gen_random_uuid(),op.tenant_id,'REMOVE_GROUP',p_issuer,p_subject,p_group);
 INSERT INTO public.baf_identity_attempt(id,tenant_id,operation_id,fence,outcome) VALUES(gen_random_uuid(),op.tenant_id,op.id,op.fence,'LATE_BINDING_CLEANUP_QUEUED');END IF;END $$;
REVOKE ALL ON FUNCTION baf_record_late_identity(uuid,text,text,text) FROM PUBLIC;

-- Login discovery must read the authenticated member's own organization before a workspace GUC exists.
CREATE POLICY baf_org_identity_discovery ON baf_organization FOR SELECT USING(EXISTS(
 SELECT 1 FROM baf_membership m WHERE m.tenant_id=baf_organization.tenant_id AND m.organization_id=baf_organization.id
 AND m.issuer=current_setting('baf.issuer',true) AND m.subject=current_setting('baf.subject',true) AND m.status='ACTIVE'));

CREATE FUNCTION baf_identity_reconcile_candidates(p_issuer text) RETURNS jsonb LANGUAGE sql SECURITY INVOKER SET search_path=pg_catalog AS $$
 SELECT coalesce(jsonb_agg(to_jsonb(r)),'[]'::jsonb) FROM (SELECT identity.issuer,identity.subject FROM
 (SELECT issuer,subject FROM public.baf_membership WHERE status='ACTIVE' UNION SELECT issuer,subject FROM public.baf_tenant_administrator WHERE status='ACTIVE') identity
 LEFT JOIN public.baf_identity_state s ON s.issuer=identity.issuer AND s.subject=identity.subject WHERE identity.issuer=p_issuer ORDER BY s.checked_at NULLS FIRST,identity.subject LIMIT 20) r $$;
CREATE FUNCTION baf_record_identity_state(p_issuer text,p_subject text,p_active boolean) RETURNS void
 LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$ DECLARE tenant uuid;BEGIN
 PERFORM 1 FROM public.baf_platform_guard WHERE singleton FOR UPDATE;
 FOR tenant IN SELECT tenant_id FROM public.baf_membership WHERE issuer=p_issuer AND subject=p_subject UNION SELECT tenant_id FROM public.baf_tenant_administrator WHERE issuer=p_issuer AND subject=p_subject ORDER BY 1 LOOP
 PERFORM 1 FROM public.baf_authorization_guard WHERE tenant_id=tenant FOR UPDATE;END LOOP;
 INSERT INTO public.baf_identity_state(issuer,subject,state) VALUES(p_issuer,p_subject,CASE WHEN p_active THEN 'ACTIVE' ELSE 'DISABLED' END)
 ON CONFLICT(issuer,subject) DO UPDATE SET state=EXCLUDED.state,checked_at=statement_timestamp();END $$;
REVOKE ALL ON FUNCTION baf_identity_reconcile_candidates(text),baf_record_identity_state(text,text,boolean) FROM PUBLIC;

CREATE OR REPLACE FUNCTION baf_guard_authority_mutation() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog AS $$
DECLARE target_tenant uuid;
BEGIN
    IF TG_OP = 'DELETE' THEN target_tenant := OLD.tenant_id;
    ELSE target_tenant := NEW.tenant_id;
    END IF;
    IF TG_OP = 'UPDATE' AND (NEW.tenant_id <> OLD.tenant_id OR NEW.id <> OLD.id) THEN
        RAISE EXCEPTION 'Authority and membership identity cannot be relocated';
    END IF;
    PERFORM 1 FROM public.baf_authorization_guard WHERE tenant_id=target_tenant FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Authorization guard is required'; END IF;
    UPDATE public.baf_authorization_guard SET revision=revision+1 WHERE tenant_id=target_tenant;
    IF TG_OP = 'DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END;
$$;

CREATE OR REPLACE FUNCTION baf_guard_permission_mutation() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog AS $$
DECLARE target_tenant uuid;
BEGIN
    IF TG_OP = 'DELETE' THEN target_tenant := OLD.tenant_id; ELSE target_tenant := NEW.tenant_id; END IF;
    IF TG_OP = 'UPDATE' AND NEW.tenant_id <> OLD.tenant_id THEN
        RAISE EXCEPTION 'Permission tenant cannot be relocated';
    END IF;
    PERFORM 1 FROM public.baf_authorization_guard WHERE tenant_id=target_tenant FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Authorization guard is required'; END IF;
    UPDATE public.baf_authorization_guard SET revision=revision+1 WHERE tenant_id=target_tenant;
    IF TG_OP = 'DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END;
$$;

CREATE OR REPLACE FUNCTION baf_guard_tenant_status_mutation() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog AS $$
BEGIN
    PERFORM 1 FROM public.baf_authorization_guard WHERE tenant_id=OLD.id FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Authorization guard is required'; END IF;
    UPDATE public.baf_authorization_guard SET revision=revision+1 WHERE tenant_id=OLD.id;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION baf_desired_admin_group(uuid,text,text) FROM PUBLIC;

CREATE FUNCTION baf_onboarding_records(p_issuer text,p_subject text,p_platform boolean,p_tenant uuid,p_collection text,p_query text,p_before uuid,p_limit integer) RETURNS jsonb
 LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$ DECLARE source text;rows jsonb;last_id uuid;amount integer;BEGIN
 PERFORM public.baf_onboard_actor(p_issuer,p_subject,p_platform,p_tenant);
 IF p_limit IS NULL OR p_limit NOT BETWEEN 1 AND 50 OR length(coalesce(p_query,''))>160 THEN RAISE EXCEPTION 'Invalid record filters' USING ERRCODE='22023';END IF;
 source:=CASE p_collection WHEN 'memberships' THEN 'baf_membership' WHEN 'invitations' THEN 'baf_tenant_invitation' WHEN 'administrators' THEN 'baf_tenant_administrator'
 WHEN 'access' THEN 'baf_access_assignment' WHEN 'approvals' THEN 'baf_admin_approval' WHEN 'operations' THEN 'baf_identity_operation' WHEN 'attempts' THEN 'baf_identity_attempt' WHEN 'audit' THEN 'baf_control_audit' ELSE NULL END;
 IF source IS NULL THEN RAISE EXCEPTION 'Unknown administrative collection' USING ERRCODE='22023';END IF;
 -- Identifiers are selected from a closed server-owned list and quoted; all values are bound.
 EXECUTE format('SELECT coalesce(jsonb_agg(x.row ORDER BY x.id DESC),''[]''::jsonb) FROM (SELECT r.id,to_jsonb(r)-''lease_token'' row FROM public.%I r WHERE r.tenant_id=$1 AND ($2 IS NULL OR position(lower($2) in lower((to_jsonb(r)-''lease_token'')::text))>0) AND ($3 IS NULL OR r.id<$3) ORDER BY r.id DESC LIMIT $4) x',source)
 INTO rows USING p_tenant,p_query,p_before,p_limit+1;
 amount:=jsonb_array_length(rows);
 IF amount>p_limit THEN rows:=rows-(amount-1);last_id:=(rows->(p_limit-1)->>'id')::uuid;END IF;
 RETURN jsonb_build_object('records',rows,'nextBefore',last_id);END $$;
REVOKE ALL ON FUNCTION baf_onboarding_records(text,text,boolean,uuid,text,text,uuid,integer) FROM PUBLIC;

ALTER TABLE baf_tenant ENABLE ROW LEVEL SECURITY;
ALTER TABLE baf_tenant FORCE ROW LEVEL SECURITY;
CREATE POLICY baf_tenant_discovery ON baf_tenant FOR SELECT USING(
 id=nullif(current_setting('baf.tenant_id',true),'')::uuid OR EXISTS(SELECT 1 FROM baf_membership m WHERE m.tenant_id=baf_tenant.id AND m.issuer=current_setting('baf.issuer',true) AND m.subject=current_setting('baf.subject',true) AND m.status='ACTIVE')
 OR EXISTS(SELECT 1 FROM baf_tenant_administrator a WHERE a.tenant_id=baf_tenant.id AND a.issuer=current_setting('baf.issuer',true) AND a.subject=current_setting('baf.subject',true) AND a.status='ACTIVE' AND a.valid_from<=statement_timestamp() AND (a.valid_to IS NULL OR a.valid_to>statement_timestamp())));
