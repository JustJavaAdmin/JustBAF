package com.justjava.justbaf.security.api;

import com.justjava.justbaf.tenant.api.TenantScope;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Live, organization-scoped direct authority. Call within a WorkspaceAccess transaction. */
public interface AuthorityService {
    record Member(UUID id, String displayName) {}
    List<AuthorityGrant> eligible(TenantScope scope, UUID initiator, String action, BigDecimal amount, String currency);
    UUID assign(TenantScope scope, UUID initiator, String action, BigDecimal amount, String currency);
    AuthorityGrant require(TenantScope scope, UUID initiator, String action, BigDecimal amount, String currency);
    List<AuthorityGrant> grants(TenantScope scope);
    AuthorityPage searchGrants(TenantScope scope,String query,UUID before);
    List<Member> searchMembers(TenantScope scope,String query);
    List<Member> members(TenantScope scope);
    AuthorityGrant grant(TenantScope scope, UUID member, String action, BigDecimal limit, String currency,
                         Instant validFrom, Instant validTo, String reason);
    void revoke(TenantScope scope, UUID grant, long expectedRevision, String reason);
}
