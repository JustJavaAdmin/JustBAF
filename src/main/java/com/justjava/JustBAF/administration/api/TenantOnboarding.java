package com.justjava.justbaf.administration.api;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import com.justjava.justbaf.identity.api.IdentityProvisioner;
import java.time.Instant;
import java.util.*;
public interface TenantOnboarding {
 record Actor(ActorIdentity identity,boolean platform,boolean tenantAdministrator,String acr,Instant authenticatedAt) {}
 record Command(UUID commandKey,long expectedRevision,String action,Map<String,Object> payload) {}
 boolean enabled();
 Map<String,Object> records(Actor actor,UUID tenant,String collection,String query,UUID before,int limit);
 Map<String,Object> snapshot(Actor actor,UUID tenant);
 List<IdentityProvisioner.Candidate> directory(Actor actor,UUID tenant,String email);
 Map<String,Object> command(Actor actor,UUID tenant,Command command);
 List<Map<String,Object>> invitations(Actor actor);
 Map<String,Object> accept(Actor actor,UUID invitation,UUID commandKey);
}
