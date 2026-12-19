package com.justjava.justbaf.administration.application;

import com.justjava.justbaf.administration.api.AdministrationAccess;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.List;
import java.util.UUID;

/** Read-only entry point. No business scope is created for an administrator. */
@Service
public class AdministrationQueries implements AdministrationAccess {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final boolean enabled;
    public AdministrationQueries(JdbcTemplate jdbc, TransactionTemplate transactions,
            @Value("${justbaf.administration.enabled:false}") boolean enabled) {
        this.jdbc=jdbc; this.transactions=transactions; this.enabled=enabled;
    }
    @Override public Overview overview(ActorIdentity actor, boolean platformEligible, boolean tenantEligible) {
        if (!enabled || (!platformEligible && !tenantEligible))
            return new Overview(enabled, platformEligible, tenantEligible, false, List.of());
        return transactions.execute(status -> {
            jdbc.queryForObject("select set_config('baf.tenant_id','',true)", String.class);
            jdbc.queryForObject("select set_config('baf.issuer',?,true)", String.class, actor.issuer());
            jdbc.queryForObject("select set_config('baf.subject',?,true)", String.class, actor.subject());
            boolean platform = platformEligible && Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from baf_platform_entitlement
                where issuer=? and subject=? and status='ACTIVE')
                """, Boolean.class, actor.issuer(), actor.subject()));
            List<Tenant> tenants = tenantEligible ? jdbc.query("""
                select t.id,t.name,t.status from baf_tenant_administrator a
                join baf_tenant t on t.id=a.tenant_id
                where a.issuer=? and a.subject=? and a.status='ACTIVE'
                  and a.valid_from <= statement_timestamp()
                  and (a.valid_to is null or a.valid_to > statement_timestamp())
                order by t.name,t.id limit 101
                """, (rs,row) -> new Tenant(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3)),
                    actor.issuer(),actor.subject()) : List.of();
            return new Overview(true,platformEligible,tenantEligible,platform,tenants);
        });
    }
}
