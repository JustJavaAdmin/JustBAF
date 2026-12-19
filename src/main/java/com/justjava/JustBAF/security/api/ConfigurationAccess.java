package com.justjava.justbaf.security.api;
import com.justjava.justbaf.tenant.api.TenantScope;
public interface ConfigurationAccess {
    boolean permits(TenantScope scope, String permission);
    void require(TenantScope scope, String permission);
    void lockActive(TenantScope scope);
}
