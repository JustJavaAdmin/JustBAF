package com.justjava.justbaf.workflow.application;

import com.justjava.justbaf.release.api.PackageReleases;
import com.justjava.justbaf.evidence.api.BusinessEvidence;
import com.justjava.justbaf.tenant.api.TenantScope;
import org.flowable.engine.delegate.*;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.UUID;

@Component("justBafActivityDelegate")
public class ManagedActivityDelegate implements JavaDelegate {
    private final JdbcTemplate jdbc;private final PackageReleases releases;private final BusinessEvidence evidence;
    public ManagedActivityDelegate(JdbcTemplate jdbc,PackageReleases releases,BusinessEvidence evidence) {this.jdbc=jdbc;this.releases=releases;this.evidence=evidence;}
    public void execute(DelegateExecution execution) {
        if(Boolean.TRUE.equals(execution.getVariable("bafSandbox"))) return;
        UUID tenant=UUID.fromString(execution.getTenantId()),id=UUID.fromString((String)execution.getVariable("bafInstanceId"));
        String previous=jdbc.queryForObject("select current_setting('baf.tenant_id',true)",String.class);
        if(previous!=null && !previous.isBlank() && !previous.equals(tenant.toString())) throw new IllegalStateException("Engine context tenant mismatch");
        jdbc.queryForObject("select set_config('baf.tenant_id',?,true)",String.class,tenant.toString());
        var row=jdbc.queryForMap("select * from baf_workflow_instance where tenant_id=? and id=?",tenant,id);
        var scope=new TenantScope(tenant,(UUID)row.get("organization_id"),(UUID)row.get("initiator_id"),(UUID)row.get("correlation_id"));
        var version=releases.version(scope,(UUID)row.get("package_version_id"));
        if(!version.definitionId().equals(execution.getProcessDefinitionId())
                || !"notification.enqueue".equals(version.content().serviceTasks().get(execution.getCurrentActivityId())))
            throw new IllegalStateException("Service capability is not allowed by this package");
        evidence.enqueue(scope,"NotificationRequested",id+"/"+execution.getCurrentActivityId());
    }
}
