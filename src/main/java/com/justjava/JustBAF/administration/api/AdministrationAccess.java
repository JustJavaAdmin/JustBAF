package com.justjava.justbaf.administration.api;

import com.justjava.justbaf.tenant.api.ActorIdentity;
import java.util.List;
import java.util.UUID;

public interface AdministrationAccess {
    record Tenant(UUID id, String name, String status) {}
    record Overview(boolean enabled, boolean platformEligible, boolean tenantEligible,
                    boolean platformAssigned, List<Tenant> tenants) {
        public Overview { tenants = List.copyOf(tenants); }
    }
    Overview overview(ActorIdentity actor, boolean platformEligible, boolean tenantEligible);
}
