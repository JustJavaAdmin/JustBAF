package com.justjava.justbaf.administration.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PlatformTenants {
    record Create(UUID commandKey,String tenantKey,String tenantName,String organizationCode,String organizationName,
                  String timeZone,String currency,String administratorName,String administratorEmail,String reason) {}
    record Created(UUID tenantId,UUID setupId,boolean replayed) {}
    record Tenant(UUID id,String tenantKey,String name,String status,long revision,Instant createdAt,UUID setupId,String setupState) {}
    record Page(List<Tenant> tenants,Instant nextBefore,UUID nextBeforeId) {public Page {tenants=List.copyOf(tenants);}}
    record Detail(Tenant tenant,String organizationName,String organizationCode,String timeZone,String currency,
                  String administratorName,String administratorEmail) {}
    boolean enabled();
    Create validate(Create command);
    Page search(PlatformBootstrap.Principal actor,String query,String status,Instant before,UUID beforeId,int limit);
    Detail detail(PlatformBootstrap.Principal actor,UUID tenantId);
    Created create(PlatformBootstrap.Principal actor,Create command);
}
