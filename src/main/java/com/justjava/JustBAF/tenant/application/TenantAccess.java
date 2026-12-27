package com.justjava.justbaf.tenant.application;

import com.justjava.justbaf.tenant.api.ActorIdentity;
import com.justjava.justbaf.tenant.api.TenantScope;
import com.justjava.justbaf.tenant.api.WorkspaceMembership;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;

@Service
public class TenantAccess implements com.justjava.justbaf.tenant.api.WorkspaceAccess {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    public TenantAccess(JdbcTemplate jdbc, TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    public List<WorkspaceMembership> memberships(ActorIdentity identity) {
        // Organization names are resolved only after establishing each membership's tenant.
        return transactions.execute(status -> {
            setIdentity(identity);
            return jdbc.query("""
                select m.id,m.tenant_id,m.organization_id,t.name tenant_name,m.display_name
                from baf_membership m join baf_tenant t on t.id=m.tenant_id
                where m.issuer=? and m.subject=? and m.status='ACTIVE' and t.status='ACTIVE'
                and exists(select 1 from baf_organization o where o.tenant_id=m.tenant_id and o.id=m.organization_id and o.status='ACTIVE')
                and not exists(select 1 from baf_identity_state i where i.issuer=m.issuer and i.subject=m.subject and i.state='DISABLED')
                order by t.name,m.id
                """, (rs, row) -> {
            UUID tenant = rs.getObject("tenant_id", UUID.class);
            UUID organization = rs.getObject("organization_id", UUID.class);
            setTenant(tenant);
            String name = jdbc.queryForObject("select name from baf_organization where tenant_id=? and id=?",
                    String.class, tenant, organization);
            return new WorkspaceMembership(rs.getObject("id", UUID.class), tenant, organization,
                    rs.getString("tenant_name"), name, rs.getString("display_name"));
        }, identity.issuer(), identity.subject());
        });
    }

    /** Every protected action revalidates identity, membership and tenant status within its transaction. */
    public <T> T inScope(ActorIdentity identity, UUID membershipId, Function<TenantScope, T> operation) {
        if (membershipId == null) throw new AccessDeniedException("Select an authorized workspace");
        return transactions.execute(status -> {
            setIdentity(identity);
            List<TenantScope> scopes = jdbc.query("""
                    select m.tenant_id,m.organization_id,m.id from baf_membership m
                    join baf_tenant t on t.id=m.tenant_id
                    where m.id=? and m.issuer=? and m.subject=? and m.status='ACTIVE' and t.status='ACTIVE'
                and exists(select 1 from baf_organization o where o.tenant_id=m.tenant_id and o.id=m.organization_id and o.status='ACTIVE')
                and not exists(select 1 from baf_identity_state i where i.issuer=m.issuer and i.subject=m.subject and i.state='DISABLED')
                    """, (rs, row) -> new TenantScope(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class),
                    rs.getObject(3, UUID.class), UUID.randomUUID()), membershipId, identity.issuer(), identity.subject());
            if (scopes.size() != 1) throw new AccessDeniedException("Workspace access unavailable");
            TenantScope scope = scopes.getFirst();
            setTenant(scope.tenantId());
            return operation.apply(scope);
        });
    }

    private void setTenant(UUID tenant) {
        jdbc.queryForObject("select set_config('baf.tenant_id', ?, true)", String.class, tenant.toString());
    }

    private void setIdentity(ActorIdentity identity) {
        // Clear any outer transaction's prior scope before resolving live membership.
        jdbc.queryForObject("select set_config('baf.tenant_id','',true)", String.class);
        jdbc.queryForObject("select set_config('baf.issuer',?,true)",String.class,identity.issuer());
        jdbc.queryForObject("select set_config('baf.subject',?,true)",String.class,identity.subject());
    }
}
