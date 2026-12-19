package com.justjava.justbaf.release.application;

import com.justjava.justbaf.release.api.*;
import com.justjava.justbaf.objects.api.*;
import com.justjava.justbaf.repository.api.*;
import com.justjava.justbaf.security.api.ConfigurationAccess;
import com.justjava.justbaf.evidence.api.BusinessEvidence;
import com.justjava.justbaf.tenant.api.TenantScope;
import org.flowable.engine.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

@Service
@Transactional(propagation=Propagation.MANDATORY)
public class ConfiguredReleases implements PackageReleases {
    private final JdbcTemplate jdbc;
    private final ConfigurationAccess access;
    private final ObjectForms objects;
    private final ModelPreparation models;
    private final BusinessEvidence evidence;
    private final RepositoryService repository;
    private final RuntimeService runtime;
    private final TaskService tasks;
    private final HistoryService history;
    private final org.springframework.transaction.support.TransactionTemplate sandbox;
    private final JsonMapper json=JsonMapper.builder().build();
    public ConfiguredReleases(JdbcTemplate jdbc,ConfigurationAccess access,ObjectForms objects,ModelPreparation models,
                              BusinessEvidence evidence,RepositoryService repository,RuntimeService runtime,TaskService tasks,HistoryService history,
                              org.springframework.transaction.PlatformTransactionManager transactionManager) {
        this.jdbc=jdbc;this.access=access;this.objects=objects;this.models=models;this.evidence=evidence;
        this.repository=repository;this.runtime=runtime;this.tasks=tasks;this.history=history;
        sandbox=new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        sandbox.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        sandbox.setTimeout(30);
    }
    public PackageDraft create(TenantScope s,ProcessBlueprint blueprint) {
        access.require(s,"configuration.write");var prepared=validate(s,blueprint);
        UUID id=UUID.randomUUID();String checksum=checksum(blueprint,prepared);
        jdbc.update("""
                insert into baf_package_draft(id,tenant_id,organization_id,package_key,title,content,checksum,state,created_by)
                values (?,?,?,?,?,cast(? as jsonb),?,'VALIDATED',?)
                """,id,s.tenantId(),s.organizationId(),blueprint.key(),blueprint.title(),json.writeValueAsString(blueprint),checksum,s.actorId());
        evidence.append(s,"PackageImported",id.toString(),"VALIDATED");return draft(s,id);
    }
    public PackageDraft revise(TenantScope s,UUID id,long revision,ProcessBlueprint blueprint) {
        access.require(s,"configuration.write");var old=draft(s,id);expect(old,revision);
        if(!Set.of("DRAFT","VALIDATED","TESTED","REVIEW").contains(old.state()) || !old.maker().equals(s.actorId()))
            throw new AccessDeniedException("Only the maker may revise an unapproved package");
        if(!old.content().key().equals(blueprint.key())) throw new IllegalArgumentException("Package key cannot change");
        var prepared=validate(s,blueprint);
        jdbc.update("""
                update baf_package_draft set content=cast(? as jsonb),title=?,checksum=?,state='VALIDATED',revision=revision+1,
                test_report=null,approved_by=null,approved_checksum=null where tenant_id=? and id=?
                """,json.writeValueAsString(blueprint),blueprint.title(),checksum(blueprint,prepared),s.tenantId(),id);
        evidence.append(s,"PackageRevised",id.toString(),"VALIDATED");return draft(s,id);
    }
    public PackageDraft draft(TenantScope s,UUID id) {
        if(!access.permits(s,"configuration.read")) throw new AccessDeniedException("Configuration read is not granted");
        var rows=jdbc.query("select * from baf_package_draft where tenant_id=? and organization_id=? and id=?",
                (rs,n) -> new PackageDraft(id,json.readValue(rs.getString("content"),ProcessBlueprint.class),rs.getString("checksum"),
                        rs.getString("state"),rs.getLong("revision"),rs.getObject("created_by",UUID.class),rs.getObject("approved_by",UUID.class),rs.getString("test_report")),
                s.tenantId(),s.organizationId(),id);
        return one(rows);
    }
    public List<PackageDraft> drafts(TenantScope s) {
        if(!access.permits(s,"configuration.read")) throw new AccessDeniedException("Configuration read is not granted");
        return jdbc.query("select id from baf_package_draft where tenant_id=? and organization_id=? order by created_at desc limit 100",
                (rs,n) -> draft(s,rs.getObject(1,UUID.class)),s.tenantId(),s.organizationId());
    }
    public ScenarioReport test(TenantScope s,UUID id,long revision,List<ProcessScenario> scenarios) {
        access.require(s,"release.test");var draft=draft(s,id);expect(draft,revision);
        if(!Set.of("DRAFT","VALIDATED","TESTED").contains(draft.state())) conflict("Packages in review or approved cannot be retested");
        if(scenarios==null || scenarios.isEmpty() || scenarios.size()>20) throw new IllegalArgumentException("Provide 1–20 synthetic scenarios");
        var prepared=validate(s,draft.content());
        ScenarioReport report;
        try {
        report=sandbox.execute(status -> {
        // Engine failures and test history are isolated from authoring; every sandbox run rolls back.
        status.setRollbackOnly();
        jdbc.queryForObject("select set_config('baf.tenant_id',?,true)",String.class,s.tenantId().toString());
        var deployment=repository.createDeployment().tenantId(s.tenantId()+"-sandbox").name("JustBAF scenario sandbox")
                .addBytes("managed.bpmn20.xml",prepared.xml()).deploy();
        var definition=repository.createProcessDefinitionQuery().deploymentId(deployment.getId()).singleResult();
        var results=new ArrayList<ScenarioReport.Result>();var covered=new HashSet<String>();var coveredEnds=new HashSet<String>();
        try {
            for(var scenario:scenarios) {
                String name=scenario==null?"Invalid scenario":scenario.name();
                try {
                    if(scenario==null || name==null || name.isBlank() || name.length()>100 || scenario.steps()==null || scenario.steps().size()>100
                            || !Set.of("APPROVED","REJECTED","COMPLETED").contains(Objects.requireNonNullElse(scenario.expectedOutcome(),"")))
                        throw new IllegalArgumentException("Scenario requires a name, bounded steps and expected outcome");
                    Map<String,Object> data=objects.validate(s,draft.content().startFormId(),Map.of(),scenario.startData());
                    var process=runtime.startProcessInstanceById(definition.getId(),UUID.randomUUID().toString(),Map.of("bafSandbox",true,"bafOutcome","COMPLETED","bafSandboxEnds",draft.content().endOutcomes()));
                    var scenarioCoverage=new HashSet<String>();
                    for(var step:scenario.steps()) {
                        var active=tasks.createTaskQuery().processInstanceId(process.getId()).list();
                        if(step==null || active.size()!=1 || !active.getFirst().getTaskDefinitionKey().equals(step.activityId())) throw new IllegalArgumentException("Scenario activity does not match execution");
                        var binding=draft.content().userTasks().get(step.activityId());
                        if(binding==null || !binding.actions().contains(step.action())) throw new IllegalArgumentException("Scenario action is not allowed");
                        data=objects.validate(s,binding.formId(),data,step.fields());
                        tasks.complete(active.getFirst().getId(),Map.of(binding.outcomeVariable(),!step.action().equals("REJECT"),"bafOutcome",outcome(step.action())));
                        scenarioCoverage.add(step.activityId()+":"+step.action());
                    }
                    if(runtime.createProcessInstanceQuery().processInstanceId(process.getId()).count()!=0) throw new IllegalArgumentException("Scenario did not reach an end state");
                    var outcome=history.createHistoricVariableInstanceQuery().processInstanceId(process.getId()).variableName("bafOutcome").singleResult();
                    if(outcome==null || !scenario.expectedOutcome().equals(outcome.getValue())) throw new IllegalArgumentException("Scenario ended with an unexpected business outcome");
                    var end=history.createHistoricVariableInstanceQuery().processInstanceId(process.getId()).variableName("bafEndActivity").singleResult();
                    if(end==null) throw new IllegalArgumentException("No explicit end outcome was recorded");coveredEnds.add(end.getValue().toString());
                    covered.addAll(scenarioCoverage);results.add(new ScenarioReport.Result(name,true,"Expected route and outcome confirmed; capabilities simulated"));
                } catch(RuntimeException error) {
                    results.add(new ScenarioReport.Result(name,false,"Scenario failed: check its data, activity sequence, allowed actions and expected outcome"));
                }
            }
        } finally {repository.deleteDeployment(deployment.getId(),true);}
        draft.content().userTasks().forEach((activity,binding) -> binding.actions().forEach(action -> {
            if(!covered.contains(activity+":"+action)) results.add(new ScenarioReport.Result("Coverage: "+activity+" / "+action,false,"Every configured task action needs a passing scenario"));
        }));
        draft.content().endOutcomes().keySet().forEach(end -> {if(!coveredEnds.contains(end)) results.add(new ScenarioReport.Result("Coverage: end "+end,false,"Every end event needs a passing scenario"));});
        boolean passed=results.stream().allMatch(ScenarioReport.Result::passed);
        return new ScenarioReport(draft.checksum(),passed,results);
        });
        } catch(RuntimeException error) {
            report=new ScenarioReport(draft.checksum(),false,List.of(new ScenarioReport.Result("Sandbox execution",false,"Execution failed safely; no test deployment or business side effect was retained")));
        }
        if(report==null) throw new IllegalStateException("Missing sandbox result");
        jdbc.update("update baf_package_draft set state=?,test_report=cast(? as jsonb),revision=revision+1 where tenant_id=? and id=?",
                report.passed()?"TESTED":"VALIDATED",json.writeValueAsString(report),s.tenantId(),id);
        evidence.append(s,"PackageTested",id.toString(),report.passed()?"PASSED":"FAILED");return report;
    }
    public void requestReview(TenantScope s,UUID id,long revision,String checksum) {
        access.require(s,"configuration.write");var draft=draft(s,id);expect(draft,revision);
        if(!draft.maker().equals(s.actorId())) throw new AccessDeniedException("Only the maker may submit this package for review");
        if(!draft.state().equals("TESTED") || !draft.checksum().equals(checksum)) conflict("Test the exact package before requesting review");
        jdbc.update("update baf_package_draft set state='REVIEW',revision=revision+1 where tenant_id=? and id=?",s.tenantId(),id);
        evidence.append(s,"PackageReviewRequested",id.toString(),"REVIEW");
    }
    public void approve(TenantScope s,UUID id,long revision,String checksum) {
        access.require(s,"release.approve");var draft=draft(s,id);expect(draft,revision);
        if(draft.maker().equals(s.actorId())) throw new AccessDeniedException("The maker cannot approve their own package");
        if(!draft.state().equals("REVIEW") || !draft.checksum().equals(checksum) || draft.testReport()==null
                || !json.readValue(draft.testReport(),ScenarioReport.class).passed()) conflict("Passing tests and the exact checksum are required");
        if(!checksum(draft.content(),validate(s,draft.content())).equals(checksum)) conflict("Package content differs from tested content");
        jdbc.update("update baf_package_draft set state='APPROVED',approved_by=?,approved_checksum=?,revision=revision+1 where tenant_id=? and id=?",
                s.actorId(),checksum,s.tenantId(),id);
        evidence.append(s,"PackageApproved",id.toString(),"APPROVED");
    }
    public PublishedPackage publish(TenantScope s,UUID id,long revision,String checksum) {
        access.require(s,"release.publish");var draft=draft(s,id);
        if(draft.state().equals("PUBLISHED") && draft.checksum().equals(checksum))
            return version(s,jdbc.queryForObject("select id from baf_package_version where tenant_id=? and draft_id=?",UUID.class,s.tenantId(),id));
        expect(draft,revision);
        if(!draft.state().equals("APPROVED") || !draft.checksum().equals(checksum) || draft.approver()==null) conflict("Independent approval of the exact checksum is required");
        var reviewer=new TenantScope(s.tenantId(),s.organizationId(),draft.approver(),s.correlationId());
        if(!access.permits(reviewer,"release.approve")) throw new AccessDeniedException("Package approver is no longer authorized");
        var prepared=validate(s,draft.content());
        if(!checksum(draft.content(),prepared).equals(checksum)) conflict("Prepared artifact differs from approval");
        int version=jdbc.queryForObject("select coalesce(max(version),0)+1 from baf_package_version where tenant_id=? and organization_id=? and package_key=?",
                Integer.class,s.tenantId(),s.organizationId(),draft.content().key());
        var deployment=repository.createDeployment().tenantId(s.tenantId().toString()).name(draft.content().title()+" v"+version)
                .addBytes("managed.bpmn20.xml",prepared.xml()).deploy();
        var definition=repository.createProcessDefinitionQuery().deploymentId(deployment.getId()).singleResult();
        UUID published=UUID.randomUUID();
        jdbc.update("""
                insert into baf_package_version(id,tenant_id,organization_id,draft_id,package_key,title,version,manifest,
                checksum,prepared_xml,definition_id,created_by,approved_by,preparation_version) values (?,?,?,?,?,?,?,cast(? as jsonb),?,?,?,?,?,'managed-v2')
                """,published,s.tenantId(),s.organizationId(),id,draft.content().key(),draft.content().title(),version,
                json.writeValueAsString(draft.content()),checksum,prepared.xml(),definition.getId(),draft.maker(),draft.approver());
        jdbc.update("update baf_package_draft set state='PUBLISHED',revision=revision+1 where tenant_id=? and id=?",s.tenantId(),id);
        activate(s,published);evidence.append(s,"PackagePublished",published.toString(),"PUBLISHED");return version(s,published);
    }
    public void activate(TenantScope s,UUID versionId) {
        access.require(s,"release.publish");var version=version(s,versionId);
        jdbc.update("""
                insert into baf_package_activation(tenant_id,organization_id,package_key,package_version_id) values (?,?,?,?)
                on conflict(tenant_id,organization_id,package_key) do update set package_version_id=excluded.package_version_id,revision=baf_package_activation.revision+1
                """,s.tenantId(),s.organizationId(),version.key(),versionId);
        evidence.append(s,"PackageActivated",versionId.toString(),"ACTIVE_FOR_NEW_STARTS");
    }
    public List<PublishedPackage> catalogue(TenantScope s) {
        return catalogueInternal(s);
    }
    public List<ReleaseVersion> versions(TenantScope s,String key) {
        access.require(s,"configuration.read");
        return jdbc.query("""
                select p.*,exists(select 1 from baf_package_activation a where a.tenant_id=p.tenant_id and a.organization_id=p.organization_id and a.package_version_id=p.id) active
                from baf_package_version p where p.tenant_id=? and p.organization_id=? and p.package_key=? order by p.version desc limit 200
                """,(r,n) -> new ReleaseVersion(new PublishedPackage(r.getObject("id",UUID.class),r.getString("package_key"),r.getString("title"),r.getInt("version"),r.getString("checksum"),r.getString("definition_id"),json.readValue(r.getString("manifest"),ProcessBlueprint.class)),r.getBoolean("active")),s.tenantId(),s.organizationId(),key);
    }
    private List<PublishedPackage> catalogueInternal(TenantScope s) {
        if(!access.permits(s,"service.initiate")) return List.of();
        return jdbc.query("select package_version_id from baf_package_activation where tenant_id=? and organization_id=? order by package_key limit 100",
                (rs,n) -> version(s,rs.getObject(1,UUID.class)),s.tenantId(),s.organizationId());
    }
    public PublishedPackage active(TenantScope s,String key) {
        if(!access.permits(s,"service.initiate")) throw new AccessDeniedException("Service initiation is not granted");
        var ids=jdbc.query("select package_version_id from baf_package_activation where tenant_id=? and organization_id=? and package_key=?",
                (rs,n) -> rs.getObject(1,UUID.class),s.tenantId(),s.organizationId(),key);return version(s,one(ids));
    }
    public PublishedPackage version(TenantScope s,UUID id) {
        return one(jdbc.query("select * from baf_package_version where tenant_id=? and organization_id=? and id=?",
                (rs,n) -> new PublishedPackage(id,rs.getString("package_key"),rs.getString("title"),rs.getInt("version"),
                        rs.getString("checksum"),rs.getString("definition_id"),json.readValue(rs.getString("manifest"),ProcessBlueprint.class)),s.tenantId(),s.organizationId(),id));
    }
    private PreparedModel validate(TenantScope s,ProcessBlueprint b) {
        if(b==null || b.key()==null || !b.key().matches("[a-z][a-z0-9-]{0,79}") || b.title()==null || b.title().isBlank() || b.title().length()>160
                || b.originalBpmn()==null || b.userTasks().size()>50 || b.serviceTasks().size()>50) throw new IllegalArgumentException("Invalid process package identity or size");
        var start=objects.form(s,b.startFormId());var schema=objects.schema(s,start.schemaId());
        var writable=new HashSet<String>();start.fields().forEach(f -> {if(f.editable()) writable.add(f.key());});
        for(var field:schema.fields()) if(field.required() && !writable.contains(field.key())) throw new IllegalArgumentException("Start form must capture every required schema field");
        var variables=new HashSet<String>();
        b.userTasks().forEach((id,binding) -> {
            if(binding==null || !objects.form(s,binding.formId()).schemaId().equals(start.schemaId()) || binding.actions().isEmpty()
                    || new HashSet<>(binding.actions()).size()!=binding.actions().size()) throw new IllegalArgumentException("Task form/actions do not match the object schema");
            if(binding.outcomeVariable()==null || !binding.outcomeVariable().matches("[a-z][A-Za-z0-9]{0,63}")
                    || binding.outcomeVariable().startsWith("baf") || !variables.add(binding.outcomeVariable())) throw new IllegalArgumentException("Each task requires its own safe boolean outcome variable");
            if("INITIATOR".equals(binding.assignment())) {
                if(!binding.actions().equals(List.of("COMPLETE"))) throw new IllegalArgumentException("Initiator tasks may only COMPLETE work, not approve it");
            } else if("AUTHORITY_BASED".equals(binding.assignment())) {
                if(!binding.preventSelfApproval() || !Set.of("APPROVE","REJECT").containsAll(binding.actions()) || binding.authorityAction()==null
                        || !binding.authorityAction().matches("[a-z][a-z0-9.-]{1,99}")) throw new IllegalArgumentException("Approval tasks require independent scoped authority");
                boolean amount=schema.fields().stream().anyMatch(f -> f.key().equals(binding.amountField()) && Set.of("DECIMAL","INTEGER").contains(f.type()));
                boolean currency=schema.fields().stream().anyMatch(f -> f.key().equals(binding.currencyField()) && Set.of("TEXT","ENUM").contains(f.type()));
                if(!amount || !currency) throw new IllegalArgumentException("Authority needs typed amount and currency fields");
            } else throw new IllegalArgumentException("Unsupported assignment strategy");
        });
        return models.prepare(b.originalBpmn().getBytes(StandardCharsets.UTF_8),b.userTasks().keySet(),b.serviceTasks(),variables,b.endOutcomes());
    }
    private String checksum(ProcessBlueprint b,PreparedModel p) {
        try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(("managed-v2\n"+json.writeValueAsString(b)+"\n"+p.checksum()).getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException ex) {throw new IllegalStateException(ex);}
    }
    public static String outcome(String action) {return switch(action) {case "APPROVE" -> "APPROVED";case "REJECT" -> "REJECTED";default -> "COMPLETED";};}
    private static void expect(PackageDraft d,long revision) {if(d.revision()!=revision) conflict("Configuration revision is stale");}
    private static void conflict(String message) {throw new ResponseStatusException(HttpStatus.CONFLICT,message);}
    private static <T> T one(List<T> rows) {if(rows.size()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Resource unavailable");return rows.getFirst();}
}
