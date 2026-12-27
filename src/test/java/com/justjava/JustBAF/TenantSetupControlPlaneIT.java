package com.justjava.justbaf;

import com.justjava.justbaf.administration.api.*;
import com.justjava.justbaf.administration.application.*;
import com.justjava.justbaf.identity.api.IamEligibility;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;
import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantSetupControlPlaneIT {
    static final PostgreSQLContainer POSTGRES=new PostgreSQLContainer("postgres:19.0");
    static final String PASSWORD=UUID.randomUUID().toString();
    final ActorIdentity identity=new ActorIdentity("https://issuer.invalid","operator");
    IamEligibility iam;PlatformTenantService service;PlatformBootstrap.Principal actor;
    static Connection admin() throws SQLException {return DriverManager.getConnection(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());}
    static Connection restricted() throws SQLException {return DriverManager.getConnection(POSTGRES.getJdbcUrl(),"baf_tenant_test_login",PASSWORD);}
    @BeforeAll static void schema() throws Exception {
        POSTGRES.start();Flyway.configure().dataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword()).load().migrate();
        try(var c=admin();var sql=c.createStatement()) {
            sql.execute(Files.readString(Path.of("justbaf-deployment/postgres/control-plane-role.sql")));
            String script=Files.readString(Path.of("justbaf-deployment/postgres/tenant-provisioning-role.sql"));sql.execute(script);sql.execute(script);
            sql.execute("create role baf_tenant_test_login login nosuperuser nobypassrls password '"+PASSWORD+"'");sql.execute("grant baf_control_executor to baf_tenant_test_login");
            sql.execute("create role baf_tenant_test_ordinary login nosuperuser nobypassrls password '"+PASSWORD+"'");
        }
    }
    @BeforeEach void fixture() throws Exception {
        try(var c=admin();var sql=c.createStatement()) {
            sql.execute("truncate baf_tenant,baf_platform_entitlement cascade");
            sql.execute("insert into baf_platform_entitlement(id,issuer,subject,status,provenance) values (gen_random_uuid(),'https://issuer.invalid','operator','ACTIVE','isolated approved fixture')");
        }
        iam=mock(IamEligibility.class);service=new PlatformTenantService(new ControlPlaneSettings(true,POSTGRES.getJdbcUrl(),"baf_tenant_test_login",PASSWORD,Set.of("mfa"),300),iam,true);
        actor=new PlatformBootstrap.Principal(identity,true,"mfa",Instant.now());
    }
    @AfterAll static void stop() {POSTGRES.stop();}
    PlatformTenants.Create command(UUID id,String key,String name) {return new PlatformTenants.Create(id,key,name,"MAIN","Main organization","UTC","NGN","Administrator","admin@example.invalid","Approved setup request");}
    long count(String table) throws Exception {try(var c=admin();var sql=c.createStatement();var rows=sql.executeQuery("select count(*) from "+table)) {rows.next();return rows.getLong(1);}}
    @Test void createsAttributablePendingSetupWithoutGrantingBusinessAccess() throws Exception {
        var result=service.create(actor,command(UUID.randomUUID(),"atlas","Atlas"));
        var detail=service.detail(actor,result.tenantId());assertThat(detail.tenant().status()).isEqualTo("PROVISIONING");
        assertThat(detail.tenant().setupState()).isEqualTo("WAITING_FOR_IDENTITY_PROVISIONING");assertThat(detail.organizationName()).isEqualTo("Main organization");
        for(String table:List.of("baf_tenant","baf_organization","baf_authorization_guard","baf_tenant_setup","baf_control_command","baf_control_audit")) assertThat(count(table)).as(table).isOne();
        assertThat(count("baf_membership")).isZero();assertThat(count("baf_tenant_administrator")).isZero();
        try(var c=admin();var sql=c.createStatement();var rows=sql.executeQuery("select issuer,subject,reason from baf_control_audit")) {
            rows.next();assertThat(rows.getString(1)).isEqualTo(identity.issuer());assertThat(rows.getString(2)).isEqualTo(identity.subject());assertThat(rows.getString(3)).isEqualTo("Approved setup request");
        }
    }
    @Test void sameCommandReplaysAndChangedPayloadOrDuplicateKeyConflicts() throws Exception {
        var c=command(UUID.randomUUID(),"atlas","Atlas");var first=service.create(actor,c);var replay=service.create(actor,c);
        assertThat(replay.replayed()).isTrue();assertThat(replay.tenantId()).isEqualTo(first.tenantId());
        assertThatThrownBy(() -> service.create(actor,command(c.commandKey(),"atlas","Changed"))).isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
        assertThatThrownBy(() -> service.create(actor,command(UUID.randomUUID(),"atlas","Atlas"))).isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
        assertThat(count("baf_control_audit")).isOne();assertThat(count("baf_tenant")).isOne();
    }
    @Test void revokedLocalEntitlementDeniesStalePrincipalAndReplay() throws Exception {
        var c=command(UUID.randomUUID(),"atlas","Atlas");var result=service.create(actor,c);
        try(var db=admin();var sql=db.createStatement()) {sql.execute("update baf_platform_entitlement set status='REVOKED'");}
        assertThatThrownBy(() -> service.create(actor,c)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.detail(actor,result.tenantId())).isInstanceOf(AccessDeniedException.class);
    }
    @Test void wrongActorCannotReadOrCreateDespitePlatformTokenEligibility() {
        var foreign=new PlatformBootstrap.Principal(new ActorIdentity(identity.issuer(),"other"),true,"mfa",Instant.now());
        assertThatThrownBy(() -> service.search(foreign,null,null,null,null,20)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.create(foreign,command(UUID.randomUUID(),"foreign","Foreign"))).isInstanceOf(AccessDeniedException.class);
    }
    @Test void sameCommandRacingCreatesOneSetupAndOneAudit() throws Exception {
        var c=command(UUID.randomUUID(),"atlas","Atlas");var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            Callable<PlatformTenants.Created> task=() -> {start.await();return service.create(actor,c);};var a=pool.submit(task);var b=pool.submit(task);start.countDown();
            var one=a.get(20,TimeUnit.SECONDS);var two=b.get(20,TimeUnit.SECONDS);
            assertThat(one.tenantId()).isEqualTo(two.tenantId());assertThat(one.replayed()).isNotEqualTo(two.replayed());
        }
        assertThat(count("baf_control_audit")).isOne();assertThat(count("baf_tenant_setup")).isOne();
    }
    @Test void inventoryKeysetAndLiteralSearchAreBounded() {
        service.create(actor,command(UUID.randomUUID(),"atlas","Atlas"));service.create(actor,command(UUID.randomUUID(),"beacon","Beacon"));service.create(actor,command(UUID.randomUUID(),"percent","Percent % Studio"));
        var first=service.search(actor,null,null,null,null,1);var second=service.search(actor,null,null,first.nextBefore(),first.nextBeforeId(),1);
        assertThat(first.tenants()).hasSize(1);assertThat(second.tenants()).hasSize(1);assertThat(first.tenants().getFirst().id()).isNotEqualTo(second.tenants().getFirst().id());
        assertThat(service.search(actor,"%","PROVISIONING",null,null,20).tenants()).extracting(PlatformTenants.Tenant::tenantKey).containsExactly("percent");
    }
    void createSql(Connection c) throws SQLException {
        var command=command(UUID.randomUUID(),"atlas","Atlas");var payload=new LinkedHashMap<String,String>();
        payload.put("tenantKey",command.tenantKey());payload.put("tenantName",command.tenantName());payload.put("organizationCode",command.organizationCode());payload.put("organizationName",command.organizationName());
        payload.put("timeZone",command.timeZone());payload.put("currency",command.currency());payload.put("administratorName",command.administratorName());payload.put("administratorEmail",command.administratorEmail());payload.put("reason",command.reason());
        try(var sql=c.prepareStatement("select * from baf_create_tenant_setup(?,?,?,?::jsonb)")) {
            sql.setString(1,identity.issuer());sql.setString(2,identity.subject());sql.setObject(3,command.commandKey());sql.setString(4,JsonMapper.builder().build().writeValueAsString(payload));sql.execute();
        }
    }
    @Test void rollbackAndAuditFailureLeaveNoPartialTenant() throws Exception {
        try(var c=restricted()) {c.setAutoCommit(false);createSql(c);c.rollback();}
        assertThat(count("baf_tenant")).isZero();assertThat(count("baf_control_command")).isZero();
        try(var c=admin();var sql=c.createStatement()) {sql.execute("revoke insert on baf_control_audit from baf_control_owner");}
        try(var c=restricted()) {assertThatThrownBy(() -> createSql(c)).isInstanceOf(SQLException.class);}
        finally {try(var c=admin();var sql=c.createStatement()) {sql.execute("grant insert on baf_control_audit to baf_control_owner");}}
        assertThat(count("baf_tenant")).isZero();assertThat(count("baf_organization")).isZero();assertThat(count("baf_control_command")).isZero();
    }
    @Test void ordinaryAndControlLoginsCannotBypassFunctionBoundary() throws Exception {
        try(var c=restricted();var sql=c.createStatement()) {
            assertThatThrownBy(() -> sql.execute("select * from baf_tenant_setup")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> sql.execute("update baf_tenant set status='ACTIVE'")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> sql.execute("set role baf_control_owner")).isInstanceOf(SQLException.class);
        }
        try(var c=DriverManager.getConnection(POSTGRES.getJdbcUrl(),"baf_tenant_test_ordinary",PASSWORD)) {assertThatThrownBy(() -> createSql(c)).isInstanceOf(SQLException.class);}
    }
    @Test void waitingCommandRechecksRevocationAfterPlatformGuard() throws Exception {
        var called=new CountDownLatch(1);doAnswer(i -> {called.countDown();return null;}).when(iam).requirePlatformAdministrator(identity);
        try(var db=admin();var pool=Executors.newSingleThreadExecutor()) {
            db.setAutoCommit(false);db.createStatement().execute("select 1 from baf_platform_guard for update");
            var future=pool.submit(() -> service.create(actor,command(UUID.randomUUID(),"atlas","Atlas")));
            assertThat(called.await(10,TimeUnit.SECONDS)).isTrue();db.createStatement().execute("update baf_platform_entitlement set status='REVOKED'");db.commit();
            assertThatThrownBy(() -> future.get(20,TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class).hasCauseInstanceOf(AccessDeniedException.class);
        }
        assertThat(count("baf_tenant")).isZero();
    }
}
