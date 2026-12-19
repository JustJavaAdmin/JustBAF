package com.justjava.justbaf.workflow.application;

import com.justjava.justbaf.release.api.PackageReleases;
import com.justjava.justbaf.objects.api.ObjectForms;
import com.justjava.justbaf.tenant.api.TenantScope;
import org.flowable.task.service.delegate.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.util.*;

@Component("justBafTaskListener")
public class ManagedTaskListener implements TaskListener {
    private final JdbcTemplate jdbc;private final PackageReleases releases;private final ObjectForms objects;private final ConfiguredWorkflows workflows;
    public ManagedTaskListener(JdbcTemplate jdbc,PackageReleases releases,ObjectForms objects,ConfiguredWorkflows workflows) {
        this.jdbc=jdbc;this.releases=releases;this.objects=objects;this.workflows=workflows;
    }
    public void notify(DelegateTask task) {
        if(Boolean.TRUE.equals(task.getVariable("bafSandbox"))) return;
        UUID tenant=UUID.fromString(task.getTenantId()),id=UUID.fromString((String)task.getVariable("bafInstanceId"));
        String previous=jdbc.queryForObject("select current_setting('baf.tenant_id',true)",String.class);
        if(previous!=null && !previous.isBlank() && !previous.equals(tenant.toString())) throw new IllegalStateException("Engine context tenant mismatch");
        jdbc.queryForObject("select set_config('baf.tenant_id',?,true)",String.class,tenant.toString());
        var row=jdbc.queryForMap("select * from baf_workflow_instance where tenant_id=? and id=?",tenant,id);
        var scope=new TenantScope(tenant,(UUID)row.get("organization_id"),(UUID)row.get("initiator_id"),(UUID)row.get("correlation_id"));
        var version=releases.version(scope,(UUID)row.get("package_version_id"));
        if(!version.definitionId().equals(task.getProcessDefinitionId())) throw new IllegalStateException("Task definition differs from pinned package");
        var binding=version.content().userTasks().get(task.getTaskDefinitionKey());
        if(binding==null) throw new IllegalStateException("Task binding is missing");
        UUID assignee=scope.actorId();
        if(binding.assignment().equals("AUTHORITY_BASED")) {
            assignee=workflows.assignReviewer(scope,binding,objects.get(scope,(UUID)row.get("object_id")).data(),scope.actorId());
        }
        objects.share(scope,(UUID)row.get("object_id"),assignee);
        jdbc.update("insert into baf_workflow_participant(tenant_id,instance_id,membership_id) values (?,?,?) on conflict do nothing",tenant,id,assignee);
        task.setAssignee(assignee.toString());
    }
}
