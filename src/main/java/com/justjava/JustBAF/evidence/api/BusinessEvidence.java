package com.justjava.justbaf.evidence.api;
import com.justjava.justbaf.tenant.api.TenantScope;
public interface BusinessEvidence {
    void append(TenantScope scope, String action, String resource, String outcome);
    void enqueue(TenantScope scope, String type, String aggregateId);
}
