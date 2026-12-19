package com.justjava.justbaf.identity.api;
import com.justjava.justbaf.tenant.api.ActorIdentity;
public interface IamEligibility {
    /** Remote preflight only; caller must not hold database locks. */
    void requirePlatformAdministrator(ActorIdentity actor);
}
