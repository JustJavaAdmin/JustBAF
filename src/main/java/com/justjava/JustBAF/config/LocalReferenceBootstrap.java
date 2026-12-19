package com.justjava.justbaf.config;

import com.justjava.justbaf.repository.api.ModelInspector;
import org.flowable.engine.RepositoryService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

/** Disposable local fixtures only. Production publication requires the full maker/checker release workstream. */
@Component
@Profile("local")
@ConditionalOnProperty(name="justbaf.bootstrap.enabled",havingValue="true")
public class LocalReferenceBootstrap implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final RepositoryService repository;
    private final ModelInspector inspector;

    public LocalReferenceBootstrap(JdbcTemplate jdbc, TransactionTemplate transactions,
                                   RepositoryService repository, ModelInspector inspector) {
        this.jdbc=jdbc; this.transactions=transactions; this.repository=repository; this.inspector=inspector;
    }

    @Override public void run(ApplicationArguments args) throws Exception {
        byte[] model=new ClassPathResource("reference/expense-approval.bpmn20.xml").getContentAsByteArray();
        var inspection=inspector.inspect(model);
        transactions.executeWithoutResult(status -> {
            seed("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa","atlas","Atlas Consulting", "alice","helen",1,2,model,inspection.checksum());
            seed("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb","beacon","Beacon Industries", "bruno","fatima",3,4,model,inspection.checksum());
        });
    }

    private void seed(String tenantId,String key,String name,String employee,String approver,int employeeSubject,
                      int approverSubject,byte[] model,String checksum) {
        UUID tenant=UUID.fromString(tenantId);
        UUID org=id(key+"-organization");
        UUID requester=id(key+"-requester");
        UUID reviewer=id(key+"-reviewer");
        jdbc.update("insert into baf_tenant(id,tenant_key,name,status) values (?,?,?,'ACTIVE') on conflict do nothing",tenant,key,name);
        jdbc.queryForObject("select set_config('baf.tenant_id',?,true)",String.class,tenantId);
        jdbc.update("insert into baf_authorization_guard(tenant_id) values (?) on conflict do nothing",tenant);
        jdbc.update("insert into baf_organization(id,tenant_id,code,name) values (?,?,'MAIN',?) on conflict do nothing",org,tenant,name);
        member(requester,tenant,org,employeeSubject,employee);
        member(reviewer,tenant,org,approverSubject,approver);
        for(String permission:java.util.List.of("configuration.read","configuration.write","release.test","release.publish","service.initiate","authority.manage","audit.read"))
            jdbc.update("insert into baf_module_permission(tenant_id,organization_id,membership_id,permission) values (?,?,?,?) on conflict do nothing",tenant,org,requester,permission);
        for(String permission:java.util.List.of("configuration.read","release.approve","service.initiate"))
            jdbc.update("insert into baf_module_permission(tenant_id,organization_id,membership_id,permission) values (?,?,?,?) on conflict do nothing",tenant,org,reviewer,permission);
        jdbc.update("""
                insert into baf_authority_grant(id,tenant_id,organization_id,membership_id,action,limit_amount,currency,valid_from)
                values (?,?,?,?,'expense.approve',1000000,'NGN','2026-01-01T00:00:00Z') on conflict do nothing
                """,id(key+"-grant"),tenant,org,reviewer);
        int count=jdbc.queryForObject("select count(*) from baf_process_release where tenant_id=? and package_key='expense-approval'",Integer.class,tenant);
        if (count==0) {
            var deployment=repository.createDeployment().tenantId(tenantId).name("LOCAL ONLY: expense reference v1")
                    .addBytes("expense-approval.bpmn20.xml",model).deploy();
            var definition=repository.createProcessDefinitionQuery().deploymentId(deployment.getId()).singleResult();
            UUID release=id(key+"-expense-v1");
            jdbc.update("""
                    insert into baf_process_release(id,tenant_id,package_key,version,definition_id,artifact_sha256,schema_version,form_version,status)
                    values (?,?,'expense-approval',1,?,?,1,1,'PUBLISHED')
                    """,release,tenant,definition.getId(),checksum);
            jdbc.update("insert into baf_active_release(tenant_id,package_key,release_id) values (?,'expense-approval',?)",tenant,release);
        }
    }

    private void member(UUID id,UUID tenant,UUID org,int subject,String name) {
        jdbc.update("""
                insert into baf_membership(id,tenant_id,organization_id,issuer,subject,display_name,status)
                values (?,?,?,'http://localhost:8081/realms/justbaf',?,?,'ACTIVE') on conflict do nothing
                """,id,tenant,org,"11111111-0000-4000-8000-"+String.format("%012d",subject),name);
    }
    private UUID id(String key) {return UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
}
