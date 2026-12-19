package com.justjava.justbaf;

import com.justjava.justbaf.config.LocalReferenceBootstrap;
import com.justjava.justbaf.expense.api.*;
import com.justjava.justbaf.repository.api.ModelInspector;
import com.justjava.justbaf.tenant.api.*;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.Executors;
import static org.assertj.core.api.Assertions.*;

/** Explicit integration gate: -Ppostgres-it. Fails, rather than silently skips, when Docker is unavailable. */
@SpringBootTest(properties="spring.flyway.enabled=true")
@ActiveProfiles("test")
@Import(OfflineIdentityConfiguration.class)
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresExpenseIT {
    @Autowired com.justjava.justbaf.objects.api.ObjectForms configuredObjects;
    @Autowired com.justjava.justbaf.release.api.PackageReleases packages;
    @Autowired com.justjava.justbaf.workflow.api.ManagedWorkflows managed;
    // Ryuk owns cleanup after JVM exit, keeping DB alive while Spring/Flowable shut down.
    static final PostgreSQLContainer POSTGRES=new PostgreSQLContainer("postgres:19.0");
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        // PER_CLASS Spring injection can run before JUnit's container beforeAll callback.
        POSTGRES.start();
        registry.add("spring.datasource.url",POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username",POSTGRES::getUsername);
        registry.add("spring.datasource.password",POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name",() -> "org.postgresql.Driver");
    }
    @Autowired WorkspaceAccess access;
    @Autowired ExpenseOperations expenses;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transactions;
    @Autowired RepositoryService repository;
    @Autowired RuntimeService runtime;
    @Autowired TaskService tasks;
    @Autowired ModelInspector inspector;
    @Autowired com.justjava.justbaf.security.api.SecurityDenials denials;
    @Autowired com.justjava.justbaf.security.api.AuthorityService authority;
    @Autowired com.justjava.justbaf.audit.api.AuditReader audit;
    @Autowired com.justjava.justbaf.commands.api.OnceCommands commands;
    private final ActorIdentity alice=identity(1),helen=identity(2),bruno=identity(3);
    private UUID aliceMembership,helenMembership,brunoMembership;

    @BeforeAll void fixtures() throws Exception {
        new LocalReferenceBootstrap(jdbc,transactions,repository,inspector).run(null);
        aliceMembership=access.memberships(alice).getFirst().id();
        helenMembership=access.memberships(helen).getFirst().id();
        brunoMembership=access.memberships(bruno).getFirst().id();
    }

    @Test void publishedExpenseCompletesWithAttributableEvidence() {
        UUID id=start(alice,aliceMembership,new StartExpense("Travel",new BigDecimal("25000.00"),UUID.randomUUID()));
        var request=access.inScope(helen,helenMembership,s -> expenses.request(s,id));
        assertThat(request.actionable()).isTrue();
        access.inScope(helen,helenMembership,s -> {expenses.complete(s,id,new CompleteExpense("APPROVE","Reviewed",0,UUID.randomUUID()));return null;});
        assertThat(access.inScope(alice,aliceMembership,s -> expenses.request(s,id)).outcome()).isEqualTo("APPROVED");
        assertThat(jdbc.queryForObject("select count(*) from baf_task_action where request_id=?",Integer.class,id)).isOne();
        assertThat(jdbc.queryForObject("select count(*) from baf_event_outbox where aggregate_id=?",Integer.class,id.toString())).isEqualTo(2);
    }

    @Test void foreignWorkspaceAndForeignRequestAreInaccessible() {
        UUID id=start(alice,aliceMembership,new StartExpense("Tenant A only",BigDecimal.TEN,UUID.randomUUID()));
        assertThatThrownBy(() -> access.inScope(alice,brunoMembership,s -> null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> access.inScope(bruno,brunoMembership,s -> expenses.request(s,id)))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    @Test void duplicateStartReturnsOriginalAndChangedPayloadConflicts() {
        UUID key=UUID.randomUUID();
        var command=new StartExpense("Duplicate submission",BigDecimal.TEN,key);
        UUID original=start(alice,aliceMembership,command);
        assertThat(start(alice,aliceMembership,command)).isEqualTo(original);
        assertThatThrownBy(() -> start(alice,aliceMembership,new StartExpense("Changed payload",BigDecimal.TEN,key)))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    @Test void callerCannotApproveOwnClaim() {
        UUID id=start(alice,aliceMembership,new StartExpense("Independent review",BigDecimal.TEN,UUID.randomUUID()));
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> {
            expenses.complete(s,id,new CompleteExpense("APPROVE","",0,UUID.randomUUID()));return null;
        })).isInstanceOf(AccessDeniedException.class);
        assertThat(access.inScope(alice,aliceMembership,s -> expenses.request(s,id)).outcome()).isEqualTo("PENDING");
    }

    @Test void rollbackRemovesBusinessObjectAuditOutboxAndEngineInstance() {
        UUID key=UUID.randomUUID();
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> {
            expenses.start(s,new StartExpense("Rollback probe",BigDecimal.TEN,key));
            throw new IllegalStateException("injected after service returns");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("select count(*) from baf_request where idempotency_key=?",Integer.class,key)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from baf_audit_event where action='ProcessStarted' and resource_id not in (select id::text from baf_request)",Integer.class)).isZero();
    }

    @Test void concurrentIdenticalCompletionHasOneEffectiveAction() throws Exception {
        UUID id=start(alice,aliceMembership,new StartExpense("Concurrent decision",BigDecimal.TEN,UUID.randomUUID()));
        var command=new CompleteExpense("APPROVE","Reviewed once",0,UUID.randomUUID());
        try(var pool=Executors.newFixedThreadPool(2)) {
            var call=(java.util.concurrent.Callable<Void>)() -> access.inScope(helen,helenMembership,s -> {expenses.complete(s,id,command);return null;});
            var first=pool.submit(call); var second=pool.submit(call);
            first.get(); second.get();
        }
        assertThat(jdbc.queryForObject("select count(*) from baf_task_action where request_id=?",Integer.class,id)).isOne();
    }

    @Test void completionFailureRollsBackTaskObjectAndEvidence() {
        UUID id=start(alice,aliceMembership,new StartExpense("Completion rollback",BigDecimal.TEN,UUID.randomUUID()));
        assertThatThrownBy(() -> access.inScope(helen,helenMembership,s -> {
            expenses.complete(s,id,new CompleteExpense("APPROVE","Rollback probe",0,UUID.randomUUID()));
            throw new IllegalStateException("injected after completion");
        })).isInstanceOf(IllegalStateException.class);
        var request=access.inScope(helen,helenMembership,s -> expenses.request(s,id));
        assertThat(request.outcome()).isEqualTo("PENDING");
        assertThat(request.actionable()).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from baf_task_action where request_id=?",Integer.class,id)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from baf_event_outbox where aggregate_id=?",Integer.class,id.toString())).isOne();
    }

    @Test void securityDenialEvidenceSurvivesBusinessRollback() {
        UUID correlation=UUID.randomUUID();
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> {
            denials.record(alice.issuer(),alice.subject(),"/workspace/requests/denied",correlation);
            throw new AccessDeniedException("injected denial");
        })).isInstanceOf(AccessDeniedException.class);
        assertThat(jdbc.queryForObject("select count(*) from baf_security_denial where correlation_id=?",Integer.class,correlation)).isOne();
    }

    @Test void equallyEligibleApproversCreateControlledConfigurationFailure() {
        UUID member=UUID.randomUUID(),grant=UUID.randomUUID(),key=UUID.randomUUID();
        UUID org=jdbc.queryForObject("select organization_id from baf_membership where id=?",UUID.class,aliceMembership);
        jdbc.update("""
                insert into baf_membership(id,tenant_id,organization_id,issuer,subject,display_name,status)
                values (?,'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',?,'http://localhost:8081/realms/justbaf','equal-reviewer','Equal reviewer','ACTIVE')
                """,member,org);
        jdbc.update("""
                insert into baf_authority_grant(id,tenant_id,organization_id,membership_id,action,limit_amount,currency,valid_from)
                values (?,'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',?,?,'expense.approve',1000000,'NGN','2026-01-01T00:00:00Z')
                """,grant,org,member);
        try {
            assertThatThrownBy(() -> start(alice,aliceMembership,new StartExpense("Ambiguous assignment",BigDecimal.TEN,key)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Multiple equally eligible");
            assertThat(jdbc.queryForObject("select count(*) from baf_request where idempotency_key=?",Integer.class,key)).isZero();
        } finally {
            jdbc.update("delete from baf_authority_grant where id=?",grant);
            jdbc.update("delete from baf_membership where id=?",member);
        }
    }

    @Test void revokedAuthorityBlocksPreviouslyAssignedTask() {
        UUID id=start(alice,aliceMembership,new StartExpense("Revoked authority",BigDecimal.TEN,UUID.randomUUID()));
        transactions.executeWithoutResult(status -> {
            jdbc.queryForObject("select revision from baf_authorization_guard where tenant_id='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa' for update",Long.class);
            jdbc.update("update baf_authority_grant set valid_to=now() where membership_id=? and action='expense.approve'",helenMembership);
        });
        try {
            assertThatThrownBy(() -> access.inScope(helen,helenMembership,s -> {
                expenses.complete(s,id,new CompleteExpense("APPROVE","",0,UUID.randomUUID()));return null;
            })).isInstanceOf(AccessDeniedException.class);
            assertThat(access.inScope(alice,aliceMembership,s -> expenses.request(s,id)).outcome()).isEqualTo("PENDING");
        } finally {
            jdbc.update("update baf_authority_grant set valid_to=null where membership_id=? and action='expense.approve'",helenMembership);
        }
    }

    @Test void rowLevelSecurityBlocksUnscopedAndForeignReadsForNonOwner() throws Exception {
        start(alice,aliceMembership,new StartExpense("RLS A",BigDecimal.TEN,UUID.randomUUID()));
        start(bruno,brunoMembership,new StartExpense("RLS B",BigDecimal.TEN,UUID.randomUUID()));
        var configured=configuredDraft("runtime-"+UUID.randomUUID().toString().substring(0,8),false);
        publishConfigured(configured.draft());
        jdbc.execute(java.nio.file.Files.readString(java.nio.file.Path.of("justbaf-deployment/postgres/runtime-role.sql")));
        transactions.executeWithoutResult(status -> {
            jdbc.execute("set local role baf_runtime");
            jdbc.queryForObject("select set_config('baf.tenant_id','',true)",String.class);
            assertThat(jdbc.queryForObject("select count(*) from baf_request",Integer.class)).isZero();
            jdbc.queryForObject("select set_config('baf.tenant_id','aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',true)",String.class);
            assertThat(jdbc.queryForObject("select count(*) from baf_request where tenant_id='bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb'",Integer.class)).isZero();
            assertThat(jdbc.queryForObject("select count(*) from baf_request",Integer.class)).isPositive();
            UUID runtimeRequest=start(alice,aliceMembership,new StartExpense("Runtime-role expense",BigDecimal.TEN,UUID.randomUUID()));
            access.inScope(helen,helenMembership,s -> {
                expenses.complete(s,runtimeRequest,new CompleteExpense("APPROVE","Non-owner review",0,UUID.randomUUID()));return null;
            });
            assertThat(access.inScope(alice,aliceMembership,s -> expenses.request(s,runtimeRequest)).outcome()).isEqualTo("APPROVED");
            UUID generic=access.inScope(alice,aliceMembership,s -> managed.start(s,configured.key(),UUID.randomUUID(),configuredValues()));
            var genericTask=access.inScope(helen,helenMembership,s -> managed.instance(s,generic)).tasks().getFirst();
            access.inScope(helen,helenMembership,s -> {managed.complete(s,generic,genericTask.id(),"APPROVE","Runtime role",0,UUID.randomUUID(),java.util.Map.of());return null;});
            assertThat(access.inScope(alice,aliceMembership,s -> managed.instance(s,generic)).outcome()).isEqualTo("APPROVED");
            access.inScope(alice,aliceMembership,s -> {
                var grant=authority.grant(s,helenMembership,"runtime.authority",BigDecimal.TEN,"NGN",java.time.Instant.now().minusSeconds(1),null,"Non-owner administration");
                authority.revoke(s,grant.id(),0,"Non-owner revocation");
                assertThat(audit.search(s,new com.justjava.justbaf.audit.api.AuditQuery("AuthorityRevoked",grant.id().toString(),null,null,null,null,10,null)).events()).hasSize(1);return null;
            });
        });
    }

    private UUID start(ActorIdentity actor,UUID member,StartExpense command) {
        return access.inScope(actor,member,s -> expenses.start(s,command));
    }
    private record ConfiguredFixture(UUID draft,UUID schema,UUID startForm,UUID reviewForm,String key) {}
    private ConfiguredFixture configuredDraft(String key,boolean hidePurpose) throws Exception {
        return configuredDraftFor(alice,aliceMembership,key,hidePurpose);
    }
    private ConfiguredFixture configuredDraftFor(ActorIdentity maker,UUID membership,String key,boolean hidePurpose) throws Exception {
        var schema=access.inScope(maker,membership,s -> configuredObjects.registerSchema(s,key,"Configured claim",java.util.List.of(
                new com.justjava.justbaf.objects.api.FieldSpec("purpose","Purpose","TEXT",true,500,null,null,null,java.util.List.of()),
                new com.justjava.justbaf.objects.api.FieldSpec("amount","Amount","DECIMAL",true,null,new BigDecimal("0.01"),new BigDecimal("1000000"),2,java.util.List.of()),
                new com.justjava.justbaf.objects.api.FieldSpec("currency","Currency","ENUM",true,null,null,null,null,java.util.List.of("NGN")))));
        var start=access.inScope(maker,membership,s -> configuredObjects.registerForm(s,key+"-start","Request",schema.id(),schema.fields().stream().map(f -> new com.justjava.justbaf.objects.api.FormField(f.key(),true)).toList()));
        var review=access.inScope(maker,membership,s -> configuredObjects.registerForm(s,key+"-review","Review",schema.id(),schema.fields().stream().filter(f -> !hidePurpose || !f.key().equals("purpose")).map(f -> new com.justjava.justbaf.objects.api.FormField(f.key(),false)).toList()));
        String model=new org.springframework.core.io.ClassPathResource("reference/managed-expense.bpmn20.xml").getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var binding=new com.justjava.justbaf.release.api.UserTaskBinding(review.id(),"AUTHORITY_BASED","expense.approve","amount","currency",java.util.List.of("APPROVE","REJECT"),"approved",true);
        var blueprint=new com.justjava.justbaf.release.api.ProcessBlueprint(key,"Configured claim",model,start.id(),java.util.Map.of("approveExpense",binding),java.util.Map.of("notifyRequester","notification.enqueue"),java.util.Map.of("approvedEnd","APPROVED","rejectedEnd","REJECTED"));
        var draft=access.inScope(maker,membership,s -> packages.create(s,blueprint));
        return new ConfiguredFixture(draft.id(),schema.id(),start.id(),review.id(),key);
    }
    private java.util.Map<String,Object> configuredValues() {return java.util.Map.of("purpose","Conference travel","amount","25000.00","currency","NGN");}
    private java.util.List<com.justjava.justbaf.release.api.ProcessScenario> scenarios() {
        return java.util.List.of(new com.justjava.justbaf.release.api.ProcessScenario("Approve",configuredValues(),
                java.util.List.of(new com.justjava.justbaf.release.api.ProcessScenario.Step("approveExpense","APPROVE",java.util.Map.of())),"APPROVED"),
                new com.justjava.justbaf.release.api.ProcessScenario("Reject",configuredValues(),
                        java.util.List.of(new com.justjava.justbaf.release.api.ProcessScenario.Step("approveExpense","REJECT",java.util.Map.of())),"REJECTED"));
    }
    private com.justjava.justbaf.release.api.PackageDraft approvedConfigured(UUID id) {
        return approvedConfiguredFor(id,alice,aliceMembership,helen,helenMembership);
    }
    private com.justjava.justbaf.release.api.PackageDraft approvedConfiguredFor(UUID id,ActorIdentity maker,UUID makerId,ActorIdentity reviewer,UUID reviewerId) {
        var draft=access.inScope(maker,makerId,s -> packages.draft(s,id));
        var test=access.inScope(maker,makerId,s -> packages.test(s,id,draft.revision(),scenarios()));
        assertThat(test.passed()).as(test.results().toString()).isTrue();
        var tested=access.inScope(maker,makerId,s -> packages.draft(s,id));
        access.inScope(maker,makerId,s -> {packages.requestReview(s,id,tested.revision(),tested.checksum());return null;});
        var review=access.inScope(reviewer,reviewerId,s -> packages.draft(s,id));
        access.inScope(reviewer,reviewerId,s -> {packages.approve(s,id,review.revision(),review.checksum());return null;});
        return access.inScope(maker,makerId,s -> packages.draft(s,id));
    }
    private com.justjava.justbaf.release.api.PublishedPackage publishConfigured(UUID id) {
        var approved=approvedConfigured(id);
        return access.inScope(alice,aliceMembership,s -> packages.publish(s,id,approved.revision(),approved.checksum()));
    }
    @Test void configuredPackageRunsThroughGenericListenerAndDelegate() throws Exception {
        var fixture=configuredDraft("generic-"+UUID.randomUUID().toString().substring(0,8),false);
        var published=publishConfigured(fixture.draft());
        UUID command=UUID.randomUUID();
        UUID id=access.inScope(alice,aliceMembership,s -> managed.start(s,fixture.key(),command,configuredValues()));
        UUID repeated=access.inScope(alice,aliceMembership,s -> managed.start(s,fixture.key(),command,configuredValues()));
        assertThat(repeated).isEqualTo(id);
        var task=access.inScope(helen,helenMembership,s -> managed.instance(s,id)).tasks().getFirst();
        assertThat(task.actionable()).isTrue();
        var completion=UUID.randomUUID();
        access.inScope(helen,helenMembership,s -> {managed.complete(s,id,task.id(),"APPROVE","Checked",0,completion,java.util.Map.of());return null;});
        access.inScope(helen,helenMembership,s -> {managed.complete(s,id,task.id(),"APPROVE","Checked",0,completion,java.util.Map.of());return null;});
        var result=access.inScope(alice,aliceMembership,s -> managed.instance(s,id));
        assertThat(result.outcome()).isEqualTo("APPROVED");assertThat(result.process().id()).isEqualTo(published.id());assertThat(result.history()).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from baf_event_outbox where event_type='NotificationRequested' and aggregate_id=?",Integer.class,id+"/notifyRequester")).isOne();
    }
    @Test void scenarioSandboxRollsBackAllEngineDeploymentsAndEffects() throws Exception {
        var fixture=configuredDraft("sandbox-"+UUID.randomUUID().toString().substring(0,8),false);
        long before=repository.createDeploymentQuery().count();
        var draft=access.inScope(alice,aliceMembership,s -> packages.draft(s,fixture.draft()));
        var failed=new com.justjava.justbaf.release.api.ProcessScenario("Wrong route",configuredValues(),java.util.List.of(),"APPROVED");
        var report=access.inScope(alice,aliceMembership,s -> packages.test(s,fixture.draft(),draft.revision(),java.util.List.of(failed)));
        assertThat(report.passed()).isFalse();assertThat(repository.createDeploymentQuery().count()).isEqualTo(before);
        assertThat(runtime.createProcessInstanceQuery().processInstanceTenantId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa-sandbox").count()).isZero();
        var updated=access.inScope(alice,aliceMembership,s -> packages.draft(s,fixture.draft()));
        assertThat(updated.state()).isEqualTo("VALIDATED");
        assertThatThrownBy(() -> access.inScope(helen,helenMembership,s -> {packages.approve(s,updated.id(),updated.revision(),updated.checksum());return null;}))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
    @Test void readOnlyWritesAndForeignConfiguredInstancesAreDenied() throws Exception {
        var fixture=configuredDraft("guarded-"+UUID.randomUUID().toString().substring(0,8),true);publishConfigured(fixture.draft());
        UUID id=access.inScope(alice,aliceMembership,s -> managed.start(s,fixture.key(),UUID.randomUUID(),configuredValues()));
        var view=access.inScope(helen,helenMembership,s -> managed.instance(s,id));
        assertThat(view.object().data()).doesNotContainKey("purpose");
        assertThatThrownBy(() -> access.inScope(helen,helenMembership,s -> {managed.complete(s,id,view.tasks().getFirst().id(),"APPROVE","",0,UUID.randomUUID(),java.util.Map.of("amount","1.00"));return null;}))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("read-only");
        assertThatThrownBy(() -> access.inScope(bruno,brunoMembership,s -> managed.instance(s,id))).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(access.inScope(helen,helenMembership,s -> managed.instance(s,id)).outcome()).isEqualTo("PENDING");
    }
    @Test void staleObjectRevisionLeavesConfiguredTaskUnchanged() throws Exception {
        var fixture=configuredDraft("stale-"+UUID.randomUUID().toString().substring(0,8),false);publishConfigured(fixture.draft());
        UUID id=access.inScope(alice,aliceMembership,s -> managed.start(s,fixture.key(),UUID.randomUUID(),configuredValues()));
        var view=access.inScope(helen,helenMembership,s -> managed.instance(s,id));
        assertThatThrownBy(() -> access.inScope(helen,helenMembership,s -> {managed.complete(s,id,view.tasks().getFirst().id(),"APPROVE","",1,UUID.randomUUID(),java.util.Map.of());return null;}))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(access.inScope(helen,helenMembership,s -> managed.instance(s,id)).history()).isEmpty();
    }
    @Test void revisedDraftInvalidatesTestsAndApprovalChecksums() throws Exception {
        var fixture=configuredDraft("revised-"+UUID.randomUUID().toString().substring(0,8),false);
        var old=access.inScope(alice,aliceMembership,s -> packages.draft(s,fixture.draft()));
        access.inScope(alice,aliceMembership,s -> packages.test(s,old.id(),old.revision(),scenarios()));
        var tested=access.inScope(alice,aliceMembership,s -> packages.draft(s,old.id()));
        var b=tested.content();var changed=new com.justjava.justbaf.release.api.ProcessBlueprint(b.key(),"Changed title",b.originalBpmn(),b.startFormId(),b.userTasks(),b.serviceTasks(),b.endOutcomes());
        var revised=access.inScope(alice,aliceMembership,s -> packages.revise(s,tested.id(),tested.revision(),changed));
        assertThat(revised.state()).isEqualTo("VALIDATED");assertThat(revised.testReport()).isNull();assertThat(revised.checksum()).isNotEqualTo(tested.checksum());
        assertThatThrownBy(() -> access.inScope(helen,helenMembership,s -> {packages.approve(s,revised.id(),revised.revision(),tested.checksum());return null;}))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
    @Test void selfReviewAndUnauthorizedConfigurationCannotSucceed() throws Exception {
        var fixture=configuredDraft("review-"+UUID.randomUUID().toString().substring(0,8),false);
        var draft=access.inScope(alice,aliceMembership,s -> packages.draft(s,fixture.draft()));
        UUID org=jdbc.queryForObject("select organization_id from baf_membership where id=?",UUID.class,aliceMembership);
        jdbc.update("insert into baf_module_permission(tenant_id,organization_id,membership_id,permission) values ('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',?,?,'release.approve')",org,aliceMembership);
        try {
            assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> {packages.approve(s,draft.id(),draft.revision(),draft.checksum());return null;}))
                    .isInstanceOf(AccessDeniedException.class).hasMessageContaining("maker");
        } finally {jdbc.update("delete from baf_module_permission where membership_id=? and permission='release.approve'",aliceMembership);}
        assertThatThrownBy(() -> access.inScope(helen,helenMembership,s -> configuredObjects.registerSchema(s,"forbidden","Forbidden",java.util.List.of())))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> access.inScope(bruno,brunoMembership,s -> packages.draft(s,draft.id())))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
    @Test void runningInstancesStayPinnedWhenActivationChanges() throws Exception {
        var fixture=configuredDraft("pinned-"+UUID.randomUUID().toString().substring(0,8),false);
        var first=publishConfigured(fixture.draft());
        UUID old=access.inScope(alice,aliceMembership,s -> managed.start(s,fixture.key(),UUID.randomUUID(),configuredValues()));
        var secondDraft=access.inScope(alice,aliceMembership,s -> packages.create(s,first.content()));var second=publishConfigured(secondDraft.id());
        UUID newer=access.inScope(alice,aliceMembership,s -> managed.start(s,fixture.key(),UUID.randomUUID(),configuredValues()));
        assertThat(access.inScope(alice,aliceMembership,s -> managed.instance(s,old)).process().id()).isEqualTo(first.id());
        assertThat(access.inScope(alice,aliceMembership,s -> managed.instance(s,newer)).process().id()).isEqualTo(second.id());
        access.inScope(alice,aliceMembership,s -> {packages.activate(s,first.id());return null;});
        assertThat(access.inScope(alice,aliceMembership,s -> packages.active(s,fixture.key())).id()).isEqualTo(first.id());
    }
    @Test void configuredCompletionRollbackPreservesTaskAndObject() throws Exception {
        var fixture=configuredDraft("atomic-"+UUID.randomUUID().toString().substring(0,8),false);publishConfigured(fixture.draft());
        UUID id=access.inScope(alice,aliceMembership,s -> managed.start(s,fixture.key(),UUID.randomUUID(),configuredValues()));
        var view=access.inScope(helen,helenMembership,s -> managed.instance(s,id));
        assertThatThrownBy(() -> access.inScope(helen,helenMembership,s -> {managed.complete(s,id,view.tasks().getFirst().id(),"APPROVE","",0,UUID.randomUUID(),java.util.Map.of());throw new IllegalStateException("rollback");}))
                .isInstanceOf(IllegalStateException.class);
        var after=access.inScope(helen,helenMembership,s -> managed.instance(s,id));assertThat(after.outcome()).isEqualTo("PENDING");assertThat(after.history()).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from baf_event_outbox where event_type='NotificationRequested' and aggregate_id=?",Integer.class,id+"/notifyRequester")).isZero();
    }
    @Test void failedPublicationCannotActivateOrRetainPartialEngineDeployment() throws Exception {
        var fixture=configuredDraft("publish-"+UUID.randomUUID().toString().substring(0,8),false);
        var first=publishConfigured(fixture.draft());
        var next=access.inScope(alice,aliceMembership,s -> packages.create(s,first.content()));var ready=approvedConfigured(next.id());
        long before=repository.createDeploymentQuery().count();
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> {packages.publish(s,ready.id(),ready.revision(),ready.checksum());throw new IllegalStateException("failure after activation");}))
                .isInstanceOf(IllegalStateException.class);
        assertThat(access.inScope(alice,aliceMembership,s -> packages.active(s,fixture.key())).id()).isEqualTo(first.id());
        assertThat(repository.createDeploymentQuery().count()).isEqualTo(before);
        assertThat(access.inScope(alice,aliceMembership,s -> packages.draft(s,ready.id())).state()).isEqualTo("APPROVED");
    }
    @Test void configuredApprovalRechecksRevokedAuthority() throws Exception {
        var fixture=configuredDraft("revoked-"+UUID.randomUUID().toString().substring(0,8),false);publishConfigured(fixture.draft());
        UUID id=access.inScope(alice,aliceMembership,s -> managed.start(s,fixture.key(),UUID.randomUUID(),configuredValues()));
        var task=access.inScope(helen,helenMembership,s -> managed.instance(s,id)).tasks().getFirst();
        jdbc.update("update baf_authority_grant set valid_to=now() where membership_id=? and action='expense.approve'",helenMembership);
        try {
            assertThatThrownBy(() -> access.inScope(helen,helenMembership,s -> {managed.complete(s,id,task.id(),"APPROVE","",0,UUID.randomUUID(),java.util.Map.of());return null;}))
                    .isInstanceOf(AccessDeniedException.class);
            assertThat(access.inScope(alice,aliceMembership,s -> managed.instance(s,id)).outcome()).isEqualTo("PENDING");
        } finally {jdbc.update("update baf_authority_grant set valid_to=null where membership_id=? and action='expense.approve'",helenMembership);}
    }
    @Test void registeredSchemaAndPublishedManifestCannotBeMutated() throws Exception {
        var fixture=configuredDraft("immutable-"+UUID.randomUUID().toString().substring(0,8),false);var published=publishConfigured(fixture.draft());
        assertThatThrownBy(() -> jdbc.update("update baf_form_version set title='Changed' where id=?",fixture.reviewForm())).isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("update baf_package_version set checksum=? where id=?","0".repeat(64),published.id())).isInstanceOf(org.springframework.dao.DataAccessException.class);
    }
    @Test void scenarioChecksActualEndBindingsRatherThanLastTaskAction() throws Exception {
        var fixture=configuredDraft("end-state-"+UUID.randomUUID().toString().substring(0,8),false);
        var draft=access.inScope(alice,aliceMembership,s -> packages.draft(s,fixture.draft()));var b=draft.content();
        var wrong=new com.justjava.justbaf.release.api.ProcessBlueprint(b.key(),b.title(),b.originalBpmn(),b.startFormId(),b.userTasks(),b.serviceTasks(),
                java.util.Map.of("approvedEnd","REJECTED","rejectedEnd","APPROVED"));
        var changed=access.inScope(alice,aliceMembership,s -> packages.revise(s,draft.id(),draft.revision(),wrong));
        var result=access.inScope(alice,aliceMembership,s -> packages.test(s,changed.id(),changed.revision(),scenarios()));
        assertThat(result.passed()).isFalse();
        assertThat(access.inScope(alice,aliceMembership,s -> packages.draft(s,changed.id())).state()).isEqualTo("VALIDATED");
    }
    @Test void sameConfiguredProcessWorksForSecondTenantWithoutCoreChanges() throws Exception {
        String key="reusable-"+UUID.randomUUID().toString().substring(0,8);
        var first=configuredDraft(key,false);publishConfigured(first.draft());
        ActorIdentity fatima=identity(4);UUID fatimaId=access.memberships(fatima).getFirst().id();
        var second=configuredDraftFor(bruno,brunoMembership,key,false);
        var approved=approvedConfiguredFor(second.draft(),bruno,brunoMembership,fatima,fatimaId);
        access.inScope(bruno,brunoMembership,s -> packages.publish(s,approved.id(),approved.revision(),approved.checksum()));
        UUID id=access.inScope(bruno,brunoMembership,s -> managed.start(s,key,UUID.randomUUID(),configuredValues()));
        var task=access.inScope(fatima,fatimaId,s -> managed.instance(s,id)).tasks().getFirst();
        assertThat(task.actionable()).isTrue();assertThat(task.assignee()).isEqualTo(fatimaId.toString());
        assertThatThrownBy(() -> access.inScope(helen,helenMembership,s -> managed.instance(s,id))).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        access.inScope(fatima,fatimaId,s -> {managed.complete(s,id,task.id(),"APPROVE","Second tenant",0,UUID.randomUUID(),java.util.Map.of());return null;});
        assertThat(access.inScope(bruno,brunoMembership,s -> managed.instance(s,id)).outcome()).isEqualTo("APPROVED");
    }
    @Test void authorityAdministrationIsScopedAuditedAndRevisionChecked() {
        String action="test."+UUID.randomUUID();
        var grant=access.inScope(alice,aliceMembership,s -> authority.grant(s,helenMembership,action,new BigDecimal("12345.6789"),"NGN",java.time.Instant.now().minusSeconds(1),null,"Temporary responsibility"));
        assertThat(access.<UUID>inScope(alice,aliceMembership,s -> authority.assign(s,aliceMembership,action,BigDecimal.TEN,"NGN"))).isEqualTo(helenMembership);
        assertThat(access.inScope(helen,helenMembership,s -> authority.require(s,aliceMembership,action,BigDecimal.TEN,"NGN")).id()).isEqualTo(grant.id());
        assertThatThrownBy(() -> access.inScope(helen,helenMembership,authority::grants)).isInstanceOf(AccessDeniedException.class);
        assertThat(access.<java.util.List<com.justjava.justbaf.security.api.AuthorityGrant>>inScope(bruno,brunoMembership,authority::grants)).noneMatch(g -> g.id().equals(grant.id()));
        assertThatThrownBy(() -> access.inScope(bruno,brunoMembership,s -> {authority.revoke(s,grant.id(),0,"Foreign tenant");return null;}))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        access.inScope(alice,aliceMembership,s -> {authority.revoke(s,grant.id(),0,"Responsibility ended");return null;});
        assertThatThrownBy(() -> access.inScope(helen,helenMembership,s -> authority.require(s,aliceMembership,action,BigDecimal.TEN,"NGN"))).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> {authority.revoke(s,grant.id(),0,"Stale retry");return null;}))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(jdbc.queryForObject("select count(*) from baf_audit_event where resource_id=?",Integer.class,grant.id().toString())).isEqualTo(2);
        assertThat(jdbc.queryForObject("select revocation_reason from baf_authority_grant where id=?",String.class,grant.id())).isEqualTo("Responsibility ended");
    }
    @Test void authorityRejectsSelfForeignInactiveAndInvalidDimensions() {
        var from=java.time.Instant.now().minusSeconds(1);
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> authority.grant(s,aliceMembership,"test.self",BigDecimal.TEN,"NGN",from,null,"Self")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> authority.grant(s,brunoMembership,"test.foreign",BigDecimal.TEN,"NGN",from,null,"Foreign")))
                .isInstanceOf(IllegalArgumentException.class);
        for(var amount:java.util.List.of(new BigDecimal("0"),new BigDecimal("1.00001"),new BigDecimal("1000000000000000")))
            assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> authority.grant(s,helenMembership,"test.invalid",amount,"NGN",from,null,"Invalid amount")))
                    .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> authority.grant(s,helenMembership,"test.valid",BigDecimal.TEN,"ngn",from,null,"Bad currency"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> authority.grant(s,helenMembership,"test.valid",BigDecimal.TEN,"NGN",from,null," "))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> authority.grant(s,helenMembership,"test.valid",BigDecimal.TEN,"NGN",from,from,"Bad interval"))).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void overlappingGrantsForOneHolderAreNotAmbiguousAndRevokeIndependently() {
        String action="test."+UUID.randomUUID();var from=java.time.Instant.now().minusSeconds(1);
        var one=access.inScope(alice,aliceMembership,s -> authority.grant(s,helenMembership,action,BigDecimal.TEN,"NGN",from,null,"First"));
        var two=access.inScope(alice,aliceMembership,s -> authority.grant(s,helenMembership,action,BigDecimal.TEN,"NGN",from,null,"Second"));
        assertThat(access.<UUID>inScope(alice,aliceMembership,s -> authority.assign(s,aliceMembership,action,BigDecimal.ONE,"NGN"))).isEqualTo(helenMembership);
        access.inScope(alice,aliceMembership,s -> {authority.revoke(s,one.id(),0,"First ended");return null;});
        assertThat(access.inScope(helen,helenMembership,s -> authority.require(s,aliceMembership,action,BigDecimal.ONE,"NGN")).id()).isEqualTo(two.id());
    }
    @Test void failedAuthorityCommandRollsBackGrantAndAudit() {
        String action="test."+UUID.randomUUID();
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> {
            authority.grant(s,helenMembership,action,BigDecimal.TEN,"NGN",java.time.Instant.now(),null,"Rollback probe");
            throw new IllegalStateException("injected after granting");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("select count(*) from baf_authority_grant where action=?",Integer.class,action)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from baf_audit_event where action='AuthorityGranted' and resource_id not in (select id::text from baf_authority_grant)",Integer.class)).isZero();
    }
    @Test void authorityEnforcesEffectiveDatesCurrencyAndOrganization() {
        String action="test."+UUID.randomUUID();var now=java.time.Instant.now();
        access.inScope(alice,aliceMembership,s -> {
            authority.grant(s,helenMembership,action,BigDecimal.TEN,"NGN",now.plusSeconds(3600),null,"Future grant");
            authority.grant(s,helenMembership,action,BigDecimal.TEN,"USD",now.minusSeconds(1),null,"Different currency");return null;
        });
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> authority.assign(s,aliceMembership,action,BigDecimal.ONE,"NGN")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> authority.assign(s,aliceMembership,action,new BigDecimal("10.01"),"USD")))
                .isInstanceOf(IllegalArgumentException.class);
        transactions.executeWithoutResult(tx -> {
            UUID org=UUID.randomUUID(),other=UUID.randomUUID();
            jdbc.update("insert into baf_organization(id,tenant_id,code,name) values (?,'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',?,'Other organization')",org,"other-"+other);
            jdbc.update("insert into baf_membership(id,tenant_id,organization_id,issuer,subject,display_name,status) values (?,'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',?,'https://identity.invalid',?,'Other member','ACTIVE')",other,org,other.toString());
            assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> authority.grant(s,other,action,BigDecimal.TEN,"NGN",now,null,"Wrong organization")))
                    .isInstanceOf(IllegalArgumentException.class);
            tx.setRollbackOnly();
        });
    }
    @Test void revocationWinsAgainstWaitingTaskCompletion() throws Exception {
        UUID request=start(alice,aliceMembership,new StartExpense("Revocation race",BigDecimal.TEN,UUID.randomUUID()));
        UUID grant=jdbc.queryForObject("select id from baf_authority_grant where membership_id=? and action='expense.approve'",UUID.class,helenMembership);
        var revoked=new java.util.concurrent.CountDownLatch(1);var commit=new java.util.concurrent.CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var revocation=pool.submit(() -> access.inScope(alice,aliceMembership,s -> {
                authority.revoke(s,grant,0,"Concurrent revocation");revoked.countDown();
                try {if(!commit.await(10,java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("Test coordination timed out");}
                catch(InterruptedException ex) {Thread.currentThread().interrupt();throw new IllegalStateException(ex);}return null;
            }));
            try {
                assertThat(revoked.await(10,java.util.concurrent.TimeUnit.SECONDS)).isTrue();
                var completion=pool.submit(() -> access.inScope(helen,helenMembership,s -> {expenses.complete(s,request,new CompleteExpense("APPROVE","Racing",0,UUID.randomUUID()));return null;}));
                assertThatThrownBy(() -> completion.get(250,java.util.concurrent.TimeUnit.MILLISECONDS)).isInstanceOf(java.util.concurrent.TimeoutException.class);
                commit.countDown();revocation.get(10,java.util.concurrent.TimeUnit.SECONDS);
                assertThatThrownBy(() -> completion.get(10,java.util.concurrent.TimeUnit.SECONDS)).hasCauseInstanceOf(AccessDeniedException.class);
                assertThat(access.inScope(alice,aliceMembership,s -> expenses.request(s,request)).outcome()).isEqualTo("PENDING");
            } finally {commit.countDown();}
        } finally {jdbc.update("update baf_authority_grant set status='ACTIVE',revision=0,revoked_by=null,revoked_at=null,revocation_reason=null where id=?",grant);}
    }
    @Test void directAdministrativeSqlParticipatesInTheGuard() throws Exception {
        var held=new java.util.concurrent.CountDownLatch(1);var release=new java.util.concurrent.CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(5)) {
            var reader=pool.submit(() -> access.inScope(alice,aliceMembership,s -> {
                authority.assign(s,aliceMembership,"expense.approve",BigDecimal.TEN,"NGN");held.countDown();
                try {if(!release.await(10,java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("Test coordination timed out");}
                catch(InterruptedException ex) {Thread.currentThread().interrupt();throw new IllegalStateException(ex);}return null;
            }));
            try {
                assertThat(held.await(10,java.util.concurrent.TimeUnit.SECONDS)).isTrue();
                var writers=java.util.List.of(
                        pool.submit(() -> jdbc.update("update baf_authority_grant set limit_amount=limit_amount where membership_id=?",helenMembership)),
                        pool.submit(() -> jdbc.update("update baf_membership set display_name=display_name where id=?",helenMembership)),
                        pool.submit(() -> jdbc.update("update baf_module_permission set permission=permission where membership_id=?",helenMembership)),
                        pool.submit(() -> jdbc.update("update baf_tenant set status=status where id='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'")));
                for(var writer:writers) assertThatThrownBy(() -> writer.get(250,java.util.concurrent.TimeUnit.MILLISECONDS)).isInstanceOf(java.util.concurrent.TimeoutException.class);
                release.countDown();reader.get(10,java.util.concurrent.TimeUnit.SECONDS);
                for(var writer:writers) assertThat(writer.get(10,java.util.concurrent.TimeUnit.SECONDS)).isPositive();
            } finally {release.countDown();}
        }
    }
    @Test void auditPaginationUsesTimestampAndIdAndExcludesNewerInserts() {
        String action="AuditPage"+UUID.randomUUID();var at=java.time.Instant.parse("2026-12-01T00:00:00Z");
        var ids=java.util.List.of(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID()).stream().sorted(java.util.Comparator.comparing(UUID::toString).reversed()).toList();
        for(var id:ids) insertAudit(id,action,"page",aliceMembership,UUID.randomUUID(),at);
        var first=access.inScope(alice,aliceMembership,s -> audit.search(s,new com.justjava.justbaf.audit.api.AuditQuery(action,null,null,null,null,null,2,null)));
        assertThat(first.events().stream().map(com.justjava.justbaf.audit.api.AuditEvent::id)).containsExactly(ids.get(0),ids.get(1));
        insertAudit(UUID.randomUUID(),action,"newer",aliceMembership,UUID.randomUUID(),at.plusSeconds(1));
        var second=access.inScope(alice,aliceMembership,s -> audit.search(s,new com.justjava.justbaf.audit.api.AuditQuery(action,null,null,null,null,null,2,first.nextCursor())));
        assertThat(second.events().stream().map(com.justjava.justbaf.audit.api.AuditEvent::id)).containsExactly(ids.get(2));
        assertThat(second.nextCursor()).isNull();
    }
    @Test void auditFiltersAreExactAndTimeBoundsAreHalfOpen() {
        String action="AuditFilter"+UUID.randomUUID();UUID correlation=UUID.randomUUID();var at=java.time.Instant.parse("2026-12-02T00:00:00Z");
        UUID expected=UUID.randomUUID();insertAudit(expected,action,"exact-resource",helenMembership,correlation,at);
        insertAudit(UUID.randomUUID(),action,"exact-resource",helenMembership,correlation,at.plusSeconds(60));
        insertAudit(UUID.randomUUID(),action,"other-resource",helenMembership,correlation,at);
        var query=new com.justjava.justbaf.audit.api.AuditQuery(action,"exact-resource",helenMembership,correlation,at,at.plusSeconds(60),10,null);
        assertThat(access.inScope(alice,aliceMembership,s -> audit.search(s,query)).events()).extracting(com.justjava.justbaf.audit.api.AuditEvent::id).containsExactly(expected);
        var injection=new com.justjava.justbaf.audit.api.AuditQuery(action,"' OR 1=1 --",null,null,null,null,10,null);
        assertThat(access.inScope(alice,aliceMembership,s -> audit.search(s,injection)).events()).isEmpty();
    }
    @Test void auditRequiresLivePermissionAndRejectsMalformedCursors() {
        assertThatThrownBy(() -> access.inScope(helen,helenMembership,s -> audit.search(s,com.justjava.justbaf.audit.api.AuditQuery.latest())))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> audit.search(s,new com.justjava.justbaf.audit.api.AuditQuery(null,null,null,null,null,null,10,"invalid!"))))
                .isInstanceOf(IllegalArgumentException.class);
        jdbc.update("delete from baf_module_permission where membership_id=? and permission='audit.read'",aliceMembership);
        try {
            assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> audit.search(s,com.justjava.justbaf.audit.api.AuditQuery.latest())))
                    .isInstanceOf(AccessDeniedException.class);
        } finally {
            jdbc.update("insert into baf_module_permission(tenant_id,organization_id,membership_id,permission) select tenant_id,organization_id,id,'audit.read' from baf_membership where id=?",aliceMembership);
        }
    }
    @Test void auditScopeExcludesOtherTenantsAndOrganizationsAndRetainsImmutableEvidence() {
        String action="AuditScope"+UUID.randomUUID();UUID id=UUID.randomUUID();
        insertAudit(id,action,"scope",aliceMembership,UUID.randomUUID(),java.time.Instant.now());
        assertThat(access.inScope(bruno,brunoMembership,s -> audit.search(s,new com.justjava.justbaf.audit.api.AuditQuery(action,null,null,null,null,null,10,null))).events()).isEmpty();
        UUID otherOrg=UUID.randomUUID();
        jdbc.update("insert into baf_organization(id,tenant_id,code,name) values (?,'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',?,'Other audit organization')",otherOrg,"audit-"+otherOrg);
        jdbc.update("insert into baf_audit_event(id,tenant_id,organization_id,actor_id,action,resource_id,outcome,correlation_id) values (?,'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',?, ?,?,'other-org','RECORDED',?)",UUID.randomUUID(),otherOrg,aliceMembership,action,UUID.randomUUID());
        assertThat(access.inScope(alice,aliceMembership,s -> audit.search(s,new com.justjava.justbaf.audit.api.AuditQuery(action,null,null,null,null,null,10,null))).events())
                .extracting(com.justjava.justbaf.audit.api.AuditEvent::id).containsExactly(id);
        assertThatThrownBy(() -> jdbc.update("update baf_audit_event set outcome='CHANGED' where id=?",id)).isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("delete from baf_audit_event where id=?",id)).isInstanceOf(org.springframework.dao.DataAccessException.class);
    }
    private void insertAudit(UUID id,String action,String resource,UUID actor,UUID correlation,java.time.Instant at) {
        jdbc.update("""
                insert into baf_audit_event(id,tenant_id,organization_id,actor_id,action,resource_id,outcome,correlation_id,occurred_at)
                select ?,tenant_id,organization_id,?,?,?,'RECORDED',?,? from baf_membership where id=?
                """,id,actor,action,resource,correlation,java.sql.Timestamp.from(at),actor);
    }
    @Test void displayedVersionCannotSilentlyChangeAtSubmission() throws Exception {
        String key="version-ux-"+UUID.randomUUID().toString().substring(0,8);
        var first=configuredDraft(key,false);var v1=publishConfigured(first.draft());
        var second=configuredDraft(key,false);var v2=publishConfigured(second.draft());UUID command=UUID.randomUUID();
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> managed.start(s,key,v1.id(),command,configuredValues())))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("updated while your form was open");
        assertThat(jdbc.queryForObject("select count(*) from baf_workflow_instance where command_key=?",Integer.class,command)).isZero();
        UUID id=access.inScope(alice,aliceMembership,s -> managed.start(s,key,v2.id(),command,configuredValues()));
        access.inScope(alice,aliceMembership,s -> {packages.activate(s,v1.id());return null;});
        assertThat(access.<UUID>inScope(alice,aliceMembership,s -> managed.start(s,key,v2.id(),command,configuredValues()))).isEqualTo(id);
        assertThat(access.inScope(alice,aliceMembership,s -> managed.instance(s,id)).process().id()).isEqualTo(v2.id());
        assertThat(access.<java.util.List<com.justjava.justbaf.release.api.ReleaseVersion>>inScope(alice,aliceMembership,s -> packages.versions(s,key))).hasSize(2);
    }
    @Test void requestSummaryPagesAreScopedDistinctAndShowAssignments() throws Exception {
        var fixture=configuredDraft("summary-"+UUID.randomUUID().toString().substring(0,8),false);publishConfigured(fixture.draft());
        var created=new java.util.HashSet<UUID>();
        for(int i=0;i<26;i++) created.add(access.inScope(alice,aliceMembership,s -> managed.start(s,fixture.key(),UUID.randomUUID(),configuredValues())));
        var first=access.inScope(helen,helenMembership,s -> managed.summaries(s,null,false));
        assertThat(first.items()).hasSize(25);assertThat(first.items()).allMatch(com.justjava.justbaf.workflow.api.WorkflowSummary::assignedToYou);
        var assigned=access.inScope(helen,helenMembership,s -> managed.assignedSummaries(s,0));
        assertThat(assigned.items()).hasSize(25);assertThat(assigned.nextTaskPage()).isEqualTo(1);
        assertThat(assigned.items()).allMatch(com.justjava.justbaf.workflow.api.WorkflowSummary::assignedToYou);
        assertThat(access.inScope(bruno,brunoMembership,s -> managed.assignedSummaries(s,0)).items()).noneMatch(x -> created.contains(x.id()));
        assertThat(first.nextCursor()).isNotNull();var second=access.inScope(helen,helenMembership,s -> managed.summaries(s,first.nextCursor(),false));
        var seen=new java.util.HashSet<UUID>();first.items().forEach(x -> seen.add(x.id()));
        for(var row:second.items()) assertThat(seen.add(row.id())).isTrue();assertThat(seen).containsAll(created);
        assertThat(access.inScope(bruno,brunoMembership,s -> managed.summaries(s,null,false)).items()).noneMatch(x -> created.contains(x.id()));
        assertThat(access.inScope(helen,helenMembership,s -> managed.summaries(s,null,true)).items()).noneMatch(x -> created.contains(x.id()));
        assertThatThrownBy(() -> access.inScope(bruno,brunoMembership,s -> managed.summaries(s,first.nextCursor(),false))).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void creationReceiptsAreAtomicIdempotentAndRejectDifferentPayloads() {
        UUID command=UUID.randomUUID();String action="ux."+UUID.randomUUID();var runs=new java.util.concurrent.atomic.AtomicInteger();
        java.util.function.Function<com.justjava.justbaf.tenant.api.TenantScope,String> create=s -> commands.execute(s,command,"authority.manage","grant.test",action,() -> {
            runs.incrementAndGet();return authority.grant(s,helenMembership,action,BigDecimal.TEN,"NGN",java.time.Instant.now().minusSeconds(1),null,"Idempotent UI").id().toString();
        });
        String one=access.inScope(alice,aliceMembership,create);assertThat(access.<String>inScope(alice,aliceMembership,create)).isEqualTo(one);assertThat(runs).hasValue(1);
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> commands.execute(s,command,"authority.manage","grant.test","changed",()->"wrong")))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        UUID failed=UUID.randomUUID();String rolledBack="ux."+UUID.randomUUID();
        assertThatThrownBy(() -> access.inScope(alice,aliceMembership,s -> commands.execute(s,failed,"authority.manage","grant.test",rolledBack,() -> {
            authority.grant(s,helenMembership,rolledBack,BigDecimal.TEN,"NGN",java.time.Instant.now().minusSeconds(1),null,"Rollback");throw new IllegalStateException("injected");
        }))).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("select count(*) from baf_command_receipt where command_key=?",Integer.class,failed)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from baf_authority_grant where action=?",Integer.class,rolledBack)).isZero();
    }
    @Test void creationReplayStillRequiresCurrentPermissionAndSerializesConcurrentCalls() throws Exception {
        UUID key=UUID.randomUUID();var runs=new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.Callable<String> call=() -> access.inScope(alice,aliceMembership,s -> commands.execute(s,key,"authority.manage","concurrent.test","same",()->{runs.incrementAndGet();return "saved";}));
        try(var pool=Executors.newFixedThreadPool(2)) {var one=pool.submit(call);var two=pool.submit(call);assertThat(one.get()).isEqualTo(two.get());}
        assertThat(runs).hasValue(1);
        jdbc.update("delete from baf_module_permission where membership_id=? and permission='authority.manage'",aliceMembership);
        try {assertThatThrownBy(call::call).isInstanceOf(AccessDeniedException.class);}
        finally {jdbc.update("insert into baf_module_permission(tenant_id,organization_id,membership_id,permission) select tenant_id,organization_id,id,'authority.manage' from baf_membership where id=?",aliceMembership);}
    }
    @Test void searchableAuthorityAndAuditChoicesRemainScopedAndExposeEvidence() {
        String action="ux."+UUID.randomUUID();var grant=access.inScope(alice,aliceMembership,s -> authority.grant(s,helenMembership,action,BigDecimal.TEN,"NGN",java.time.Instant.now().minusSeconds(1),null,"Visible reason"));
        var found=access.inScope(alice,aliceMembership,s -> authority.searchGrants(s,grant.id().toString(),null));
        assertThat(found.items()).hasSize(1);assertThat(found.items().getFirst().creationReason()).isEqualTo("Visible reason");
        assertThat(found.items().getFirst().effectiveStatus()).isEqualTo("Currently effective");
        assertThat(access.inScope(bruno,brunoMembership,s -> authority.searchGrants(s,grant.id().toString(),null)).items()).isEmpty();
        assertThat(access.inScope(alice,aliceMembership,s -> authority.searchGrants(s,"%",null)).items()).isEmpty();
        assertThat(access.<java.util.List<com.justjava.justbaf.security.api.AuthorityService.Member>>inScope(alice,aliceMembership,s -> authority.searchMembers(s,helenMembership.toString()))).extracting(com.justjava.justbaf.security.api.AuthorityService.Member::id).containsExactly(helenMembership);
        assertThat(access.inScope(alice,aliceMembership,s -> audit.options(s,"Helen")).members()).hasSize(1);
        assertThat(access.inScope(bruno,brunoMembership,s -> audit.options(s,"Helen")).members()).isEmpty();
    }
    private static ActorIdentity identity(int n) {
        return new ActorIdentity("http://localhost:8081/realms/justbaf","11111111-0000-4000-8000-"+String.format("%012d",n));
    }
}
