package com.justjava.justbaf.tenant.api;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
public interface WorkspaceAccess {
    List<WorkspaceMembership> memberships(ActorIdentity identity);
    <T> T inScope(ActorIdentity identity, UUID membershipId, Function<TenantScope,T> operation);
}
