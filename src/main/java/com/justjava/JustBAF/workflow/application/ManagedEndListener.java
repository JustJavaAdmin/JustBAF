package com.justjava.justbaf.workflow.application;

import com.justjava.justbaf.release.api.PackageReleases;
import com.justjava.justbaf.tenant.api.TenantScope;
import org.flowable.engine.delegate.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.util.*;

@Component("justBafEndListener")
public class ManagedEndListener implements ExecutionListener {
    private final JdbcTemplate jdbc;private final PackageReleases releases;
    public ManagedEndListener(JdbcTemplate jdbc,PackageReleases releases) {this.jdbc=jdbc;this.releases=releases;}
    public void notify(DelegateExecution execution) {
        String outcome;
        if(Boolean.TRUE.equals(execution.getVariable("bafSandbox"))) {
            Object configured=execution.getVariable("bafSandboxEnds");
            if(!(configured instanceof Map<?,?> ends) || !(ends.get(execution.getCurrentActivityId()) instanceof String value))
                throw new IllegalStateException("Sandbox end binding is missing");
            outcome=value;
        } else {
            UUID tenant=UUID.fromString(execution.getTenantId()),id=UUID.fromString((String)execution.getVariable("bafInstanceId"));
            String current=jdbc.queryForObject("select current_setting('baf.tenant_id',true)",String.class);
            if(current!=null && !current.isBlank() && !current.equals(tenant.toString())) throw new IllegalStateException("Engine context tenant mismatch");
            jdbc.queryForObject("select set_config('baf.tenant_id',?,true)",String.class,tenant.toString());
            var row=jdbc.queryForMap("select * from baf_workflow_instance where tenant_id=? and id=?",tenant,id);
            var scope=new TenantScope(tenant,(UUID)row.get("organization_id"),(UUID)row.get("initiator_id"),(UUID)row.get("correlation_id"));
            var process=releases.version(scope,(UUID)row.get("package_version_id"));
            if(!process.definitionId().equals(execution.getProcessDefinitionId())) throw new IllegalStateException("End definition differs from pinned package");
            outcome=process.content().endOutcomes().get(execution.getCurrentActivityId());
        }
        if(outcome==null || !Set.of("APPROVED","REJECTED","COMPLETED").contains(outcome)) throw new IllegalStateException("End outcome is not configured");
        execution.setVariable("bafOutcome",outcome);execution.setVariable("bafEndActivity",execution.getCurrentActivityId());
    }
}
