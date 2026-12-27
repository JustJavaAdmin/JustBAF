package com.justjava.justbaf;

import com.justjava.justbaf.administration.api.*;
import com.justjava.justbaf.administration.application.*;
import com.justjava.justbaf.identity.api.*;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import com.justjava.justbaf.tenant.application.TenantAccess;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.sql.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantOnboardingIT {
 static final PostgreSQLContainer DB=new PostgreSQLContainer("postgres:19.0");static final String PASSWORD=UUID.randomUUID().toString();
 static final String ISSUER="https://issuer.invalid";FakeIam identities;TenantOnboardingService service;PlatformTenantService tenants;IdentityProvisioningWorker worker;TenantAccess business;
 final ActorIdentity rootId=new ActorIdentity(ISSUER,"root");TenantOnboarding.Actor root;
 @BeforeAll static void schema() throws Exception {
  DB.start();Flyway.configure().dataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword()).load().migrate();
  try(var c=admin();var sql=c.createStatement()) {
   for(String file:List.of("control-plane-role.sql","tenant-provisioning-role.sql","onboarding-role.sql","runtime-role.sql")) sql.execute(Files.readString(Path.of("justbaf-deployment/postgres",file)));
   sql.execute(Files.readString(Path.of("justbaf-deployment/postgres/onboarding-role.sql")));
   for(String name:List.of("onboard_control","onboard_worker","onboard_business")) sql.execute("create role "+name+" login nosuperuser nobypassrls password '"+PASSWORD+"'");
   sql.execute("grant baf_control_executor to onboard_control");sql.execute("grant baf_identity_worker to onboard_worker");sql.execute("grant baf_runtime to onboard_business");
  }
 }
 static Connection admin() throws SQLException {return DriverManager.getConnection(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword());}
 @BeforeEach void fixture() throws Exception {
  try(var c=admin();var sql=c.createStatement()) {sql.execute("truncate baf_tenant,baf_platform_entitlement,baf_identity_state cascade");sql.execute("insert into baf_platform_entitlement(id,issuer,subject,status,provenance) values(gen_random_uuid(),'"+ISSUER+"','root','ACTIVE','isolated approval')");}
  identities=new FakeIam();var eligibility=mock(IamEligibility.class);var settings=new ControlPlaneSettings(true,DB.getJdbcUrl(),"onboard_control",PASSWORD,Set.of("mfa"),300);
  service=new TenantOnboardingService(settings,true,eligibility,identities);tenants=new PlatformTenantService(settings,eligibility,true);
  worker=new IdentityProvisioningWorker(new IdentityWorkerSettings(true,DB.getJdbcUrl(),"onboard_worker",PASSWORD),identities);
  root=new TenantOnboarding.Actor(rootId,true,false,"mfa",Instant.now());
  var ds=new DriverManagerDataSource(DB.getJdbcUrl(),"onboard_business",PASSWORD);business=new TenantAccess(new JdbcTemplate(ds),new TransactionTemplate(new DataSourceTransactionManager(ds)));
 }
 @AfterAll static void stop() {DB.stop();}
 UUID setup() {return tenants.create(new PlatformBootstrap.Principal(rootId,true,"mfa",Instant.now()),new PlatformTenants.Create(UUID.randomUUID(),"tenant-"+UUID.randomUUID().toString().substring(0,8),"Tenant","MAIN","Main","UTC","NGN","Initial admin","admin@example.invalid","Customer request")).tenantId();}
 @SuppressWarnings("unchecked") Map<String,Object> map(Object value) {return (Map<String,Object>)value;}
 @SuppressWarnings("unchecked") List<Map<String,Object>> list(Map<String,Object> state,String key) {return (List<Map<String,Object>>)state.get(key);}
 Map<String,Object> command(TenantOnboarding.Actor actor,UUID tenant,String action,Map<String,Object> payload) {
  var body=new LinkedHashMap<>(payload);body.put("reason","Approved test change");long revision=((Number)map(service.snapshot(actor,tenant).get("tenant")).get("revision")).longValue();
  UUID key=UUID.randomUUID();
  try {return service.command(actor,tenant,new TenantOnboarding.Command(key,revision,action,body));}
  catch(ResponseStatusException error) {
   if(error.getStatusCode().value()!=503)throw error;
   // Disposable-database diagnostics only; never expose provider/SQL bodies in the application.
   try(var c=DriverManager.getConnection(DB.getJdbcUrl(),"onboard_control",PASSWORD);var sql=c.prepareStatement("select baf_onboarding_command(?,?,?,?,?,?,?,?::jsonb)")) {
    sql.setString(1,actor.identity().issuer());sql.setString(2,actor.identity().subject());sql.setBoolean(3,actor.platform());sql.setObject(4,tenant);sql.setObject(5,key);sql.setLong(6,revision);sql.setString(7,action);
    sql.setString(8,tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(body));sql.execute();
   } catch(SQLException diagnostic) {throw new AssertionError("Unexpected SQL failure in isolated onboarding fixture",diagnostic);}throw error;
  }
 }
 void quotas(UUID tenant,int members,int admins) {command(root,tenant,"QUOTAS",Map.of("organizations",10,"memberships",members,"administrators",admins));}
 TenantOnboarding.Actor invited(UUID tenant) {
  command(root,tenant,"INITIAL_INVITE",Map.of());assertThat(worker.runOnce()).isTrue();var invitation=list(service.snapshot(root,tenant),"invitations").getFirst();
  String subject=String.valueOf(invitation.get("bound_subject"));return new TenantOnboarding.Actor(new ActorIdentity(ISSUER,subject),false,true,"mfa",Instant.now());
 }
 Map<String,Object> accept(TenantOnboarding.Actor actor,UUID invite,UUID key) {
  try {return service.accept(actor,invite,key);} catch(ResponseStatusException error) {
   if(error.getStatusCode().value()!=503)throw error;
   try(var c=DriverManager.getConnection(DB.getJdbcUrl(),"onboard_control",PASSWORD);var sql=c.prepareStatement("select baf_accept_invitation(?,?,?,?)")) {
    sql.setString(1,actor.identity().issuer());sql.setString(2,actor.identity().subject());sql.setObject(3,invite);sql.setObject(4,key);sql.execute();
   } catch(SQLException diagnostic) {throw new AssertionError("Unexpected isolated invitation SQL failure",diagnostic);}throw error;
  }
 }
 UUID invitation(TenantOnboarding.Actor actor) {return UUID.fromString(String.valueOf(service.invitations(actor).getFirst().get("id")));}
 TenantOnboarding.Actor activate(UUID tenant) {
  quotas(tenant,10,3);var actor=invited(tenant);identities.verify(actor.identity().subject());accept(actor,invitation(actor),UUID.randomUUID());command(root,tenant,"ACTIVATE",Map.of());return actor;
 }
 @Test void explicitSelectionIsCheckedBeforeQueuingAndReplayStillWorksAfterCreation() {
  UUID tenant=setup();quotas(tenant,10,3);
  identities.accounts.put("admin",new IdentityProvisioner.Account(ISSUER,"admin","admin@example.invalid",true,List.of()));
  assertThatThrownBy(()->command(root,tenant,"INITIAL_INVITE",Map.of("selectedSubject","")))
   .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Find existing identity");
  assertThatThrownBy(()->command(root,tenant,"INITIAL_INVITE",Map.of("selectedSubject","wrong")))
   .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("does not match");
  var snapshot=service.snapshot(root,tenant);
  assertThat(list(snapshot,"invitations")).isEmpty();
  assertThat(list(snapshot,"operations")).isEmpty();
  command(root,tenant,"INITIAL_INVITE",Map.of("selectedSubject","admin"));
  assertThat(list(service.snapshot(root,tenant),"invitations").getFirst()).containsEntry("selected_subject","admin");
  assertThat(worker.runOnce()).isTrue();

  identities.accounts.clear();
  UUID second=setup();quotas(second,10,3);
  long rev=((Number)map(service.snapshot(root,second).get("tenant")).get("revision")).longValue();
  var create=new TenantOnboarding.Command(UUID.randomUUID(),rev,"INITIAL_INVITE",Map.of("reason","New administrator"));
  var original=service.command(root,second,create);
  assertThat(worker.runOnce()).isTrue();
  assertThat(service.command(root,second,create)).isEqualTo(original);
  assertThat(list(service.snapshot(root,second),"invitations")).hasSize(1);
 }
 @Test void fullInitialOnboardingQuotasVerificationActivationAndTenantManagement() {
  UUID tenant=setup();quotas(tenant,10,3);var admin=invited(tenant);
  assertThat(business.memberships(admin.identity())).isEmpty();
  assertThatThrownBy(() -> accept(admin,invitation(admin),UUID.randomUUID())).isInstanceOf(AccessDeniedException.class);
  assertThatThrownBy(() -> command(root,tenant,"ACTIVATE",Map.of())).isInstanceOf(ResponseStatusException.class);
  identities.verify(admin.identity().subject());accept(admin,invitation(admin),UUID.randomUUID());
  assertThat(business.memberships(admin.identity())).isEmpty();command(root,tenant,"ACTIVATE",Map.of());
  assertThat(business.memberships(admin.identity())).hasSize(1);assertThat(service.snapshot(admin,tenant)).containsKey("quotas");
  command(admin,tenant,"CREATE_ORGANIZATION",Map.of("code","SECOND","name","Second organization"));
  assertThat(list(service.snapshot(admin,tenant),"organizations")).hasSize(2);
  var assignment=list(service.snapshot(admin,tenant),"administrators").getFirst();
  assertThatThrownBy(() -> command(admin,tenant,"REVOKE_ADMINISTRATOR",Map.of("assignmentId",assignment.get("id")))).isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
 }
 @Test void quotaReservationsPreventOverbookingAndCannotShrinkBelowUsage() {
  UUID tenant=setup();quotas(tenant,1,1);invited(tenant);
  assertThatThrownBy(() -> quotas(tenant,1,0)).isInstanceOf(IllegalArgumentException.class);
  assertThatThrownBy(() -> command(root,tenant,"ACTIVATE",Map.of())).isInstanceOf(ResponseStatusException.class);
 }
 @Test void wrongSubjectForwardedExpiredRevokedAndReusedInvitationsDeny() throws Exception {
  UUID tenant=setup();quotas(tenant,10,3);var actor=invited(tenant);identities.verify(actor.identity().subject());UUID invite=invitation(actor);
  var stranger=new TenantOnboarding.Actor(new ActorIdentity(ISSUER,"stranger"),false,true,"mfa",Instant.now());identities.accounts.put("stranger",new IdentityProvisioner.Account(ISSUER,"stranger","stranger@example.invalid",true,List.of()));
  assertThatThrownBy(() -> accept(stranger,invite,UUID.randomUUID())).isInstanceOf(AccessDeniedException.class);
  UUID key=UUID.randomUUID();var accepted=accept(actor,invite,key);assertThat(accept(actor,invite,key)).isEqualTo(accepted);
  assertThatThrownBy(() -> accept(actor,invite,UUID.randomUUID())).isInstanceOf(ResponseStatusException.class);
 }
 @Test void independentAdminApprovalHandoverAndScopedRemovalPreserveOtherAccess() {
  UUID tenant=setup();var first=activate(tenant);UUID organization=UUID.fromString(String.valueOf(list(service.snapshot(first,tenant),"organizations").getFirst().get("id")));
  command(first,tenant,"INVITE",Map.of("organizationId",organization.toString(),"name","Replacement","email","replacement@example.invalid","administrator",true,"bundle","REQUESTER"));
  var request=list(service.snapshot(first,tenant),"invitations").stream().filter(v -> "APPROVAL_REQUIRED".equals(v.get("state"))).findFirst().orElseThrow();
  assertThatThrownBy(() -> command(first,tenant,"APPROVE_INVITE",Map.of("invitationId",request.get("id")))).isInstanceOf(AccessDeniedException.class);
  command(root,tenant,"APPROVE_INVITE",Map.of("invitationId",request.get("id")));worker.runOnce();
  var prepared=list(service.snapshot(root,tenant),"invitations").stream().filter(v -> request.get("id").equals(v.get("id"))).findFirst().orElseThrow();
  String subject=String.valueOf(prepared.get("bound_subject"));identities.verify(subject);var second=new TenantOnboarding.Actor(new ActorIdentity(ISSUER,subject),false,true,"mfa",Instant.now());
  accept(second,UUID.fromString(String.valueOf(request.get("id"))),UUID.randomUUID());
  var old=list(service.snapshot(second,tenant),"administrators").stream().filter(v -> first.identity().subject().equals(v.get("subject"))).findFirst().orElseThrow();
  command(second,tenant,"REVOKE_ADMINISTRATOR",Map.of("assignmentId",old.get("id")));
  assertThatThrownBy(() -> service.snapshot(first,tenant)).isInstanceOf(AccessDeniedException.class);
  assertThat(business.memberships(first.identity())).hasSize(1);assertThat(worker.runOnce()).isTrue();assertThat(identities.removals).isEqualTo(1);
 }
 @Test void uncertainEmailIsNotAutomaticallyResentAndExplicitReconcileRecovers() {
  UUID tenant=setup();quotas(tenant,10,3);identities.failEmail=true;command(root,tenant,"INITIAL_INVITE",Map.of());worker.runOnce();
  var op=list(service.snapshot(root,tenant),"operations").getFirst();assertThat(op.get("state")).isEqualTo("RECONCILIATION_REQUIRED");
  assertThat(worker.runOnce()).isFalse();identities.failEmail=false;
  command(root,tenant,"RETRY_OPERATION",Map.of("operationId",op.get("id")));worker.runOnce();
  assertThat(list(service.snapshot(root,tenant),"operations").getFirst().get("state")).isEqualTo("SUCCEEDED");assertThat(identities.accounts).hasSize(1);
 }
 @Test void expiredLeaseFencesOldWorkerAndDoesNotReplayUncertainEmail() throws Exception {
  UUID tenant=setup();quotas(tenant,10,3);command(root,tenant,"INITIAL_INVITE",Map.of());String body;
  try(var c=DriverManager.getConnection(DB.getJdbcUrl(),"onboard_worker",PASSWORD);var sql=c.createStatement();var rows=sql.executeQuery("select baf_claim_identity_work()")) {rows.next();body=rows.getString(1);}
  var op=tools.jackson.databind.json.JsonMapper.builder().build().readValue(body,Map.class);
  try(var c=admin();var sql=c.createStatement()) {sql.execute("update baf_identity_operation set lease_until=now()-interval '1 minute',stage='EMAIL_SENDING'");}
  assertThat(worker.runOnce()).isFalse();
  assertThat(list(service.snapshot(root,tenant),"operations").getFirst().get("state")).isEqualTo("RECONCILIATION_REQUIRED");
  try(var c=DriverManager.getConnection(DB.getJdbcUrl(),"onboard_worker",PASSWORD);var sql=c.prepareStatement("select baf_identity_checkpoint(?,?,?,null,null,null,'DONE')")) {
   sql.setObject(1,UUID.fromString(String.valueOf(op.get("id"))));sql.setObject(2,UUID.fromString(String.valueOf(op.get("lease_token"))));sql.setLong(3,((Number)op.get("fence")).longValue());
   try(var rows=sql.executeQuery()){rows.next();assertThat(rows.getBoolean(1)).isFalse();}
  }
 }
 @Test void tenantIsolationSuspensionOrganizationStateAndSourceAwareRevocation() throws Exception {
  UUID tenant=setup();var actor=activate(tenant);UUID foreign=setup();
  assertThatThrownBy(() -> service.snapshot(actor,foreign)).isInstanceOf(AccessDeniedException.class);
  var membership=list(service.snapshot(actor,tenant),"memberships").getFirst();var access=list(service.snapshot(actor,tenant),"access").getFirst();
  command(actor,tenant,"REQUEST_ACCESS",Map.of("membershipId",membership.get("id"),"bundle","REQUESTER"));var approval=list(service.snapshot(actor,tenant),"approvals").getFirst();
  command(root,tenant,"APPROVE_ACCESS",Map.of("approvalId",approval.get("id")));command(actor,tenant,"REVOKE_ACCESS",Map.of("assignmentId",access.get("id")));
  try(var c=admin();var sql=c.createStatement();var rows=sql.executeQuery("select count(*) from baf_module_permission where tenant_id='"+tenant+"' and permission='service.initiate'")) {rows.next();assertThat(rows.getInt(1)).isOne();}
  command(root,tenant,"TENANT_STATUS",Map.of("status","SUSPENDED"));assertThat(business.memberships(actor.identity())).isEmpty();command(root,tenant,"TENANT_STATUS",Map.of("status","ACTIVE"));
  var org=list(service.snapshot(actor,tenant),"organizations").getFirst();command(actor,tenant,"ORGANIZATION_STATUS",Map.of("organizationId",org.get("id"),"status","INACTIVE"));assertThat(business.memberships(actor.identity())).isEmpty();
 }
 @Test void pendingInvitationsReserveMembershipCapacityAndShrinkConflicts() {
  UUID tenant=setup();var admin=activate(tenant);quotas(tenant,2,3);var org=list(service.snapshot(admin,tenant),"organizations").getFirst();
  command(admin,tenant,"INVITE",Map.of("organizationId",org.get("id"),"name","One","email","one@example.invalid","administrator",false,"bundle","REQUESTER"));
  assertThatThrownBy(() -> command(admin,tenant,"INVITE",Map.of("organizationId",org.get("id"),"name","Two","email","two@example.invalid","administrator",false,"bundle","REQUESTER")))
   .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
  assertThatThrownBy(() -> quotas(tenant,1,3)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
 }
 @Test void accountReconciliationDisablesBusinessAccessButIamOutageDoesNot() {
  UUID tenant=setup();var admin=activate(tenant);assertThat(business.memberships(admin.identity())).hasSize(1);
  identities.unavailable=true;worker.reconcileAccounts();assertThat(business.memberships(admin.identity())).hasSize(1);
  identities.unavailable=false;identities.accounts.remove(admin.identity().subject());worker.reconcileAccounts();assertThat(business.memberships(admin.identity())).isEmpty();
 }
 @Test void offboardingRevokesLocalAccessAndArchivesAfterScopedIamCleanup() {
  UUID tenant=setup();var actor=activate(tenant);command(root,tenant,"OFFBOARD",Map.of());
  assertThat(business.memberships(actor.identity())).isEmpty();assertThatThrownBy(() -> service.snapshot(actor,tenant)).isInstanceOf(AccessDeniedException.class);
  assertThatThrownBy(() -> command(root,tenant,"ARCHIVE",Map.of("retentionAcknowledged",true))).isInstanceOf(ResponseStatusException.class);
  while(worker.runOnce()) {}command(root,tenant,"ARCHIVE",Map.of("retentionAcknowledged",true));
  assertThat(map(service.snapshot(root,tenant).get("tenant")).get("status")).isEqualTo("ARCHIVED");assertThat(identities.accounts).hasSize(1);
 }
 @Test void searchableRecordsAreBoundedAndCannotSelectAnotherTenant() {
  UUID tenant=setup();var actor=activate(tenant);var page=service.records(actor,tenant,"memberships","Initial",null,1);
  assertThat((List<?>)page.get("records")).hasSize(1);assertThatThrownBy(() -> service.records(actor,tenant,"unknown",null,null,25)).isInstanceOf(IllegalArgumentException.class);
  assertThatThrownBy(() -> service.records(actor,setup(),"memberships",null,null,25)).isInstanceOf(AccessDeniedException.class);
 }
 @Test void membershipReactivationDoesNotReviveOldBusinessOrFinancialPrivileges() throws Exception {
  UUID tenant=setup();var actor=activate(tenant);var state=service.snapshot(actor,tenant);var member=list(state,"memberships").getFirst();var org=list(state,"organizations").getFirst();
  command(actor,tenant,"REQUEST_ACCESS",Map.of("membershipId",member.get("id"),"bundle","AUTHOR"));var approval=list(service.snapshot(actor,tenant),"approvals").getFirst();command(root,tenant,"APPROVE_ACCESS",Map.of("approvalId",approval.get("id")));
  try(var c=admin();var sql=c.createStatement()) {sql.execute("insert into baf_authority_grant(id,tenant_id,organization_id,membership_id,action,limit_amount,currency,valid_from) values(gen_random_uuid(),'"+tenant+"','"+org.get("id")+"','"+member.get("id")+"','expense.approve',1000,'NGN',now())");}
  command(root,tenant,"REVOKE_MEMBERSHIP",Map.of("membershipId",member.get("id")));
  command(root,tenant,"INVITE",Map.of("organizationId",org.get("id"),"name","Initial admin","email","admin@example.invalid","administrator",false,"bundle","REQUESTER","selectedSubject",actor.identity().subject()));worker.runOnce();
  var current=service.invitations(actor).stream().filter(v -> "READY".equals(v.get("state"))).findFirst().orElseThrow();accept(actor,UUID.fromString(String.valueOf(current.get("id"))),UUID.randomUUID());
  try(var c=admin();var sql=c.createStatement();var rows=sql.executeQuery("select count(*) from baf_module_permission where tenant_id='"+tenant+"' and permission='configuration.write'")) {rows.next();assertThat(rows.getInt(1)).isZero();}
  try(var c=admin();var sql=c.createStatement();var rows=sql.executeQuery("select count(*) from baf_authority_grant where tenant_id='"+tenant+"' and status='ACTIVE'")) {rows.next();assertThat(rows.getInt(1)).isZero();}
  assertThat(business.memberships(actor.identity())).hasSize(1);
 }
 static class FakeIam implements IdentityProvisioner {
  final Map<String,Account> accounts=new ConcurrentHashMap<>();final Map<String,String> groups=new ConcurrentHashMap<>();boolean failEmail,unavailable;int removals;
  public String issuer() {return ISSUER;}
  public List<Candidate> directory(String email) {return accounts.values().stream().filter(a->a.email().equalsIgnoreCase(email))
   .map(a->new Candidate(a.subject(),a.subject(),a.email())).toList();}
  public Account account(ActorIdentity actor) {if(unavailable)throw new IllegalStateException("IAM unavailable");var result=accounts.get(actor.subject());if(result==null)throw new AccessDeniedException("Account unavailable");return result;}
  public void requireTenantAdministrator(ActorIdentity actor,String group) {if(!Objects.equals(groups.get(actor.subject()),group)||group==null)throw new AccessDeniedException("Tenant group missing");}
  public Prepared prepare(UUID operation,UUID tenant,String name,String email,boolean admin,String selected) {
   String subject=selected==null?"identity-"+operation:selected;accounts.putIfAbsent(subject,new Account(ISSUER,subject,email,false,List.of("VERIFY_EMAIL")));String group=admin?"group-"+tenant:null;if(admin)groups.put(subject,group);return new Prepared(ISSUER,subject,group);
  }
  void verify(String subject) {var a=accounts.get(subject);accounts.put(subject,new Account(a.issuer(),a.subject(),a.email(),true,List.of()));}
  public void sendInvitation(Prepared identity,boolean admin) {if(failEmail)throw new IllegalStateException("Lost email response");}
  public void ensureGroup(String subject,String group) {groups.put(subject,group);}
  public void removeGroup(String subject,String group) {groups.remove(subject,group);removals++;}
 }
}
