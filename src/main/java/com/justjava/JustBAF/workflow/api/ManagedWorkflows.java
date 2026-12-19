package com.justjava.justbaf.workflow.api;
import com.justjava.justbaf.tenant.api.TenantScope;
import java.util.*;
public interface ManagedWorkflows {
    UUID start(TenantScope scope,String packageKey,UUID commandKey,Map<String,Object> values);
    UUID start(TenantScope scope,String packageKey,UUID expectedVersion,UUID commandKey,Map<String,Object> values);
    WorkflowInstance instance(TenantScope scope,UUID id);
    List<WorkflowInstance> instances(TenantScope scope);
    WorkflowPage summaries(TenantScope scope,UUID before,boolean initiatedByYou);
    WorkflowPage assignedSummaries(TenantScope scope,int page);
    void complete(TenantScope scope,UUID instanceId,String taskId,String action,String comments,long expectedRevision,UUID commandKey,Map<String,Object> values);
}
