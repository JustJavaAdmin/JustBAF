package com.justjava.justbaf.workflow.application;

import com.justjava.justbaf.workflow.api.*;
import com.justjava.justbaf.release.api.*;
import com.justjava.justbaf.objects.api.*;
import com.justjava.justbaf.security.api.ConfigurationAccess;
import com.justjava.justbaf.security.api.AuthorityService;
import com.justjava.justbaf.tenant.api.TenantScope;
import com.justjava.justbaf.evidence.api.BusinessEvidence;
import org.flowable.engine.*;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

@Service
@Transactional(propagation=Propagation.MANDATORY)
public class ConfiguredWorkflows implements ManagedWorkflows {
    private final JdbcTemplate jdbc;
    private final ConfigurationAccess access;
    private final AuthorityService authority;
    private final PackageReleases releases;
    private final ObjectForms objects;
    private final BusinessEvidence evidence;
    private final RuntimeService runtime;
    private final TaskService tasks;
    private final HistoryService history;
    private final JsonMapper json=JsonMapper.builder().enable(tools.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).build();
    public ConfiguredWorkflows(JdbcTemplate jdbc,ConfigurationAccess access,PackageReleases releases,ObjectForms objects,
                               BusinessEvidence evidence,RuntimeService runtime,TaskService tasks,HistoryService history,AuthorityService authority) {
        this.jdbc=jdbc;this.access=access;this.releases=releases;this.objects=objects;
        this.evidence=evidence;this.runtime=runtime;this.tasks=tasks;this.history=history;
        this.authority=authority;
    }
    public UUID start(TenantScope s,String key,UUID commandKey,Map<String,Object> values) {
        return start(s,key,null,commandKey,values);
    }
    public UUID start(TenantScope s,String key,UUID expectedVersion,UUID commandKey,Map<String,Object> values) {
        access.require(s,"service.initiate");if(commandKey==null) throw new IllegalArgumentException("A command identity is required");
        var prior=jdbc.queryForList("select id,package_version_id,command_hash from baf_workflow_instance where tenant_id=? and organization_id=? and initiator_id=? and command_key=?",
                s.tenantId(),s.organizationId(),s.actorId(),commandKey);
        var process=prior.isEmpty()?releases.active(s,key):releases.version(s,(UUID)prior.getFirst().get("package_version_id"));
        if(!process.key().equals(key)) conflict("Command identity was used for another service");
        if(expectedVersion!=null && !expectedVersion.equals(process.id())) conflict("This service was updated while your form was open. Reload and review the current version before submitting.");
        var data=objects.validate(s,process.content().startFormId(),Map.of(),values);
        String hash=hash(Map.of("packageKey",key,"values",data));
        if(!prior.isEmpty()) {
            if(!hash.equals(prior.getFirst().get("command_hash"))) conflict("Command identity was used for different input");
            return (UUID)prior.getFirst().get("id");
        }
        var object=objects.create(s,process.content().startFormId(),data);UUID id=UUID.randomUUID();
        jdbc.update("""
                insert into baf_workflow_instance(id,tenant_id,organization_id,package_version_id,object_id,initiator_id,command_key,command_hash,correlation_id)
                values (?,?,?,?,?,?,?,?,?)
                """,id,s.tenantId(),s.organizationId(),process.id(),object.id(),s.actorId(),commandKey,hash,s.correlationId());
        var execution=runtime.startProcessInstanceById(process.definitionId(),id.toString(),Map.of("bafInstanceId",id.toString(),"bafOutcome","COMPLETED"));
        if(!s.tenantId().toString().equals(execution.getTenantId())) throw new IllegalStateException("Engine tenant mismatch");
        jdbc.update("update baf_workflow_instance set engine_instance_id=? where tenant_id=? and id=?",execution.getId(),s.tenantId(),id);
        evidence.append(s,"ManagedProcessStarted",id.toString(),"STARTED");evidence.enqueue(s,"ManagedProcessStarted",id.toString());return id;
    }
    public WorkflowInstance instance(TenantScope s,UUID id) {
        var rows=jdbc.queryForList("""
                select i.* from baf_workflow_instance i where i.tenant_id=? and i.organization_id=? and i.id=?
                and (i.initiator_id=? or exists(select 1 from baf_workflow_participant p where p.tenant_id=i.tenant_id and p.instance_id=i.id and p.membership_id=?))
                """,s.tenantId(),s.organizationId(),id,s.actorId(),s.actorId());
        if(rows.size()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Request unavailable");
        var row=rows.getFirst();var process=releases.version(s,(UUID)row.get("package_version_id"));
        var object=objects.get(s,(UUID)row.get("object_id"));String engineId=(String)row.get("engine_instance_id");
        var active=tasks.createTaskQuery().taskTenantId(s.tenantId().toString()).processInstanceId(engineId).list();
        var views=active.stream().map(task -> new WorkflowTask(task.getId(),task.getTaskDefinitionKey(),task.getName(),task.getAssignee(),
                process.content().userTasks().get(task.getTaskDefinitionKey()),s.actorId().toString().equals(task.getAssignee()))).toList();
        String outcome="PENDING";
        if(runtime.createProcessInstanceQuery().processInstanceId(engineId).count()==0) {
            var recorded=history.createHistoricVariableInstanceQuery().processInstanceId(engineId).variableName("bafOutcome").singleResult();
            outcome=recorded==null?"COMPLETED":recorded.getValue().toString();
        }
        var actions=jdbc.query("select * from baf_workflow_action where tenant_id=? and instance_id=? order by occurred_at,id",
                (rs,n) -> new WorkflowAction(rs.getString("activity_id"),rs.getString("actor_name"),rs.getString("action"),rs.getString("comments"),
                        rs.getLong("object_revision"),rs.getTimestamp("occurred_at").toInstant()),s.tenantId(),id);
        // A form's hidden fields are not leaked through the transaction/API read model.
        var visible=new HashSet<String>();
        if(s.actorId().equals(row.get("initiator_id"))) objects.form(s,process.content().startFormId()).fields().forEach(f -> visible.add(f.key()));
        for(var task:views) if(task.actionable() && task.binding()!=null) objects.form(s,task.binding().formId()).fields().forEach(f -> visible.add(f.key()));
        var ownActivities=jdbc.query("select activity_id from baf_workflow_action where tenant_id=? and instance_id=? and actor_id=?",
                (rs,n) -> rs.getString(1),s.tenantId(),id,s.actorId());
        for(String activity:ownActivities) {var binding=process.content().userTasks().get(activity);if(binding!=null) objects.form(s,binding.formId()).fields().forEach(f -> visible.add(f.key()));}
        var filtered=new LinkedHashMap<String,Object>();object.data().forEach((k,v) -> {if(visible.contains(k)) filtered.put(k,v);});
        return new WorkflowInstance(id,process,new BusinessObject(object.id(),object.schemaId(),filtered,object.revision()),outcome,views,actions);
    }
    public List<WorkflowInstance> instances(TenantScope s) {
        return jdbc.query("""
                select i.id from baf_workflow_instance i where i.tenant_id=? and i.organization_id=?
                and (i.initiator_id=? or exists(select 1 from baf_workflow_participant p
                where p.tenant_id=i.tenant_id and p.instance_id=i.id and p.membership_id=?)) order by i.created_at desc,i.id limit 100
                """,(rs,n) -> instance(s,rs.getObject(1,UUID.class)),s.tenantId(),s.organizationId(),s.actorId(),s.actorId());
    }
    public WorkflowPage summaries(TenantScope s,UUID before,boolean initiatedByYou) {
        access.lockActive(s);
        var args=new ArrayList<Object>(List.of(s.tenantId(),s.organizationId(),s.actorId(),s.actorId()));
        var sql=new StringBuilder("""
                select i.id,i.engine_instance_id,i.created_at,p.title,p.version from baf_workflow_instance i
                join baf_package_version p on p.tenant_id=i.tenant_id and p.id=i.package_version_id
                where i.tenant_id=? and i.organization_id=? and (i.initiator_id=? or exists(
                select 1 from baf_workflow_participant w where w.tenant_id=i.tenant_id and w.instance_id=i.id and w.membership_id=?))
                """);
        if(initiatedByYou) {sql.append(" and i.initiator_id=?");args.add(s.actorId());}
        if(before!=null) {
            var cursor=jdbc.queryForList("""
                    select i.created_at from baf_workflow_instance i where i.tenant_id=? and i.organization_id=? and i.id=?
                    and (i.initiator_id=? or exists(select 1 from baf_workflow_participant w where w.tenant_id=i.tenant_id and w.instance_id=i.id and w.membership_id=?))
                    """,s.tenantId(),s.organizationId(),before,s.actorId(),s.actorId());
            if(cursor.isEmpty()) throw new IllegalArgumentException("Request cursor is unavailable; restart your search");
            sql.append(" and (i.created_at,i.id)<(?,?)");args.add(cursor.getFirst().get("created_at"));args.add(before);
        }
        sql.append(" order by i.created_at desc,i.id desc limit 26");
        var rows=jdbc.queryForList(sql.toString(),args.toArray());boolean more=rows.size()>25;
        if(more) rows=rows.subList(0,25);
        if(rows.isEmpty()) return new WorkflowPage(List.of(),null);
        var engineIds=rows.stream().map(r -> (String)r.get("engine_instance_id")).toList();
        var assigned=new HashSet<String>();tasks.createTaskQuery().taskTenantId(s.tenantId().toString()).processInstanceIdIn(engineIds)
                .taskAssignee(s.actorId().toString()).list().forEach(t -> assigned.add(t.getProcessInstanceId()));
        var ended=new HashSet<String>();history.createHistoricProcessInstanceQuery().processInstanceIds(new HashSet<>(engineIds)).finished().list()
                .forEach(p -> ended.add(p.getId()));
        var outcomes=new HashMap<String,String>();history.createHistoricVariableInstanceQuery().processInstanceIds(engineIds).variableName("bafOutcome").list()
                .forEach(v -> outcomes.put(v.getProcessInstanceId(),String.valueOf(v.getValue())));
        var items=rows.stream().map(r -> {String engine=(String)r.get("engine_instance_id");return new WorkflowSummary((UUID)r.get("id"),(String)r.get("title"),((Number)r.get("version")).intValue(),
                ((java.sql.Timestamp)r.get("created_at")).toInstant(),ended.contains(engine)?outcomes.getOrDefault(engine,"COMPLETED"):"PENDING",assigned.contains(engine));}).toList();
        return new WorkflowPage(items,more?items.getLast().id():null);
    }
    public WorkflowPage assignedSummaries(TenantScope s,int page) {
        access.lockActive(s);if(page<0 || page>1000) throw new IllegalArgumentException("Task page is out of range; restart the task list");
        var active=tasks.createTaskQuery().taskTenantId(s.tenantId().toString()).taskAssignee(s.actorId().toString())
                .processVariableExists("bafInstanceId").orderByTaskCreateTime().desc().orderByTaskId().desc().listPage(page*25,26);
        boolean more=active.size()>25;if(more) active=active.subList(0,25);
        if(active.isEmpty()) return new WorkflowPage(List.of(),null,null);
        var ids=active.stream().map(org.flowable.task.api.Task::getProcessInstanceId).toList();
        var args=new ArrayList<Object>(List.of(s.tenantId(),s.organizationId(),s.actorId(),s.actorId()));args.addAll(ids);
        var rows=jdbc.queryForList("""
                select i.id,i.engine_instance_id,i.created_at,p.title,p.version from baf_workflow_instance i
                join baf_package_version p on p.tenant_id=i.tenant_id and p.id=i.package_version_id
                where i.tenant_id=? and i.organization_id=? and (i.initiator_id=? or exists(select 1 from baf_workflow_participant w
                where w.tenant_id=i.tenant_id and w.instance_id=i.id and w.membership_id=?)) and i.engine_instance_id in (
                """+String.join(",",Collections.nCopies(ids.size(),"?"))+")",args.toArray());
        rows.sort(Comparator.comparingInt(r -> ids.indexOf((String)r.get("engine_instance_id"))));
        var items=rows.stream().map(r -> new WorkflowSummary((UUID)r.get("id"),(String)r.get("title"),((Number)r.get("version")).intValue(),
                ((java.sql.Timestamp)r.get("created_at")).toInstant(),"PENDING",true)).toList();
        return new WorkflowPage(items,null,more?page+1:null);
    }
    public void complete(TenantScope s,UUID id,String taskId,String action,String comments,long revision,UUID commandKey,Map<String,Object> values) {
        access.lockActive(s);
        if(commandKey==null || action==null || comments==null || comments.length()>2000 || values==null || revision<0)
            throw new IllegalArgumentException("Provide a valid action, revision, comments and command identity");
        comments=comments.strip();if(action.equals("REJECT") && comments.isBlank()) throw new IllegalArgumentException("A rejection reason is required");
        String hash=hash(Map.of("instance",id,"task",taskId,"action",action,"comments",comments,"revision",revision,"values",values));
        var view=instance(s,id);
        var prior=jdbc.queryForList("select command_hash,activity_id from baf_workflow_action where tenant_id=? and actor_id=? and command_key=?",
                s.tenantId(),s.actorId(),commandKey);
        if(!prior.isEmpty()) {
            if(!hash.equals(prior.getFirst().get("command_hash"))) conflict("Command identity was used for a different decision");
            authority(s,view.process().content().userTasks().get(prior.getFirst().get("activity_id")),view.object().data(),initiator(s,id));return;
        }
        var task=view.tasks().stream().filter(t -> t.id().equals(taskId) && t.actionable()).findFirst()
                .orElseThrow(() -> new AccessDeniedException("Task is no longer assigned to this actor"));
        var binding=task.binding();if(binding==null || !binding.actions().contains(action)) throw new IllegalArgumentException("This action is not allowed by the task binding");
        var updated=objects.apply(s,view.object().id(),binding.formId(),revision,values);
        var decision=authority(s,binding,updated.data(),initiator(s,id));
        String actorName=jdbc.queryForObject("select display_name from baf_membership where tenant_id=? and id=?",String.class,s.tenantId(),s.actorId());
        jdbc.update("""
                insert into baf_workflow_action(id,tenant_id,instance_id,task_id,activity_id,actor_id,actor_name,action,comments,
                command_key,command_hash,object_revision,authority_evidence) values (?,?,?,?,?,?,?,?,?,?,?,?,cast(? as jsonb))
                """,UUID.randomUUID(),s.tenantId(),id,taskId,task.activityId(),s.actorId(),actorName,action,comments,commandKey,hash,updated.revision(),json.writeValueAsString(decision));
        tasks.complete(taskId,Map.of(binding.outcomeVariable(),!action.equals("REJECT"),"bafOutcome",outcome(action)));
        evidence.append(s,"ManagedTaskCompleted",id.toString(),action);evidence.enqueue(s,"ManagedTaskCompleted",id.toString());
    }
    Map<String,Object> authority(TenantScope s,UserTaskBinding binding,Map<String,Object> data,UUID initiator) {
        if(binding==null) throw new IllegalArgumentException("Task binding is missing");
        if(binding.assignment().equals("INITIATOR")) {
            if(!s.actorId().equals(initiator)) throw new AccessDeniedException("Only the initiator may perform this task");
            return Map.of("policy","initiator-v1","actor",s.actorId(),"result","PERMIT");
        }
        if(s.actorId().equals(initiator)) throw new AccessDeniedException("Self approval is prohibited");
        var grant=authority.require(s,initiator,binding.authorityAction(),amount(binding,data),String.valueOf(data.get(binding.currencyField())));
        return Map.of("policy","authority-v2","grantId",grant.id(),"limit",grant.limitAmount(),"amount",data.get(binding.amountField()),
                "currency",data.get(binding.currencyField()),"result","PERMIT");
    }
    UUID assignReviewer(TenantScope s,UserTaskBinding binding,Map<String,Object> data,UUID initiator) {
        return authority.assign(s,initiator,binding.authorityAction(),amount(binding,data),String.valueOf(data.get(binding.currencyField())));
    }
    private BigDecimal amount(UserTaskBinding binding,Map<String,Object> data) {
        Object amount=data.get(binding.amountField()),currency=data.get(binding.currencyField());
        if(amount==null || currency==null || !(amount instanceof Number) || new BigDecimal(amount.toString()).signum()<=0
                || !currency.toString().matches("[A-Z]{3}")) throw new IllegalArgumentException("Authority amount and currency are invalid");
        return new BigDecimal(amount.toString());
    }
    UUID initiator(TenantScope s,UUID id) {return jdbc.queryForObject("select initiator_id from baf_workflow_instance where tenant_id=? and organization_id=? and id=?",UUID.class,s.tenantId(),s.organizationId(),id);}
    private String hash(Object value) {
        try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsString(value).getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException ex) {throw new IllegalStateException(ex);}
    }
    private static String outcome(String action) {return switch(action) {case "APPROVE" -> "APPROVED";case "REJECT" -> "REJECTED";default -> "COMPLETED";};}
    private static void conflict(String message) {throw new ResponseStatusException(HttpStatus.CONFLICT,message);}
}
