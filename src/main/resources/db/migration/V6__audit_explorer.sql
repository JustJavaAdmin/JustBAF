CREATE INDEX baf_audit_page ON baf_audit_event(tenant_id,organization_id,occurred_at DESC,id DESC);
CREATE INDEX baf_audit_action_page ON baf_audit_event(tenant_id,organization_id,action,occurred_at DESC,id DESC);
CREATE INDEX baf_audit_correlation ON baf_audit_event(tenant_id,organization_id,correlation_id,occurred_at DESC,id DESC);
