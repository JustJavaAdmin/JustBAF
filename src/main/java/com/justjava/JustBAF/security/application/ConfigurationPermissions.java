package com.justjava.justbaf.security.application;

import com.justjava.justbaf.security.api.ConfigurationAccess;
import com.justjava.justbaf.tenant.api.TenantScope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(propagation=Propagation.MANDATORY)
public class ConfigurationPermissions implements ConfigurationAccess {
    private final JdbcTemplate jdbc;
    public ConfigurationPermissions(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public boolean permits(TenantScope s,String permission) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from baf_module_permission p join baf_membership m
                on m.tenant_id=p.tenant_id and m.id=p.membership_id join baf_tenant t on t.id=m.tenant_id
                where p.tenant_id=? and p.organization_id=? and p.membership_id=? and p.permission=?
                and m.organization_id=p.organization_id and m.status='ACTIVE' and t.status='ACTIVE')
                """,Boolean.class,s.tenantId(),s.organizationId(),s.actorId(),permission));
    }
    public void require(TenantScope s,String permission) {
        lockActive(s);
        if(!permits(s,permission)) throw new AccessDeniedException("This configuration permission is not granted");
    }
    public void lockActive(TenantScope s) {
        jdbc.queryForObject("select revision from baf_authorization_guard where tenant_id=? for update",Long.class,s.tenantId());
        boolean active=Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from baf_membership m join baf_tenant t on t.id=m.tenant_id
                where m.tenant_id=? and m.organization_id=? and m.id=? and m.status='ACTIVE' and t.status='ACTIVE')
                """,Boolean.class,s.tenantId(),s.organizationId(),s.actorId()));
        if(!active) throw new AccessDeniedException("Workspace membership is no longer active");
    }
}
