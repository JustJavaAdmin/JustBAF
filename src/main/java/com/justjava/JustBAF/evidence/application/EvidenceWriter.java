package com.justjava.justbaf.evidence.application;

import com.justjava.justbaf.tenant.api.TenantScope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class EvidenceWriter implements com.justjava.justbaf.evidence.api.BusinessEvidence {
    private final JdbcTemplate jdbc;

    public EvidenceWriter(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional(propagation = Propagation.MANDATORY)
    public void append(TenantScope scope, String action, String resource, String outcome) {
        jdbc.update("""
                insert into baf_audit_event(id,tenant_id,organization_id,actor_id,action,resource_id,outcome,correlation_id)
                values (?,?,?,?,?,?,?,?)
                """, UUID.randomUUID(), scope.tenantId(), scope.organizationId(), scope.actorId(), action,
                resource, outcome, scope.correlationId());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(TenantScope scope, String type, String aggregateId) {
        jdbc.update("""
                insert into baf_event_outbox(id,tenant_id,organization_id,event_type,aggregate_id,correlation_id,payload)
                values (?,?,?,?,?,?,cast(? as jsonb))
                """, UUID.randomUUID(), scope.tenantId(), scope.organizationId(), type, aggregateId,
                scope.correlationId(), "{}");
    }
}
