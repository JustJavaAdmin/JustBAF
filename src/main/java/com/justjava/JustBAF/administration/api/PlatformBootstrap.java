package com.justjava.justbaf.administration.api;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import java.time.Instant;
import java.util.UUID;
public interface PlatformBootstrap {
    record Principal(ActorIdentity identity, boolean platformEligible, String acr, Instant authenticatedAt) {}
    record Readiness(String state) {}
    record Result(UUID entitlementId, boolean replayed) {}
    Readiness readiness(Principal actor);
    Result consume(Principal actor, UUID commandKey);
}
