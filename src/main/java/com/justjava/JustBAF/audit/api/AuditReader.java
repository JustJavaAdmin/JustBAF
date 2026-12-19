package com.justjava.justbaf.audit.api;
import com.justjava.justbaf.tenant.api.TenantScope;
public interface AuditReader {
    AuditPage search(TenantScope scope,AuditQuery query);
    AuditOptions options(TenantScope scope,String memberSearch);
}
