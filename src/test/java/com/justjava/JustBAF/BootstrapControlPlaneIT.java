package com.justjava.justbaf;

import com.justjava.justbaf.administration.api.PlatformBootstrap;
import com.justjava.justbaf.administration.application.BootstrapSettings;
import com.justjava.justbaf.administration.application.ControlledPlatformBootstrap;
import com.justjava.justbaf.identity.api.IamEligibility;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class BootstrapControlPlaneIT {
    static final PostgreSQLContainer POSTGRES=new PostgreSQLContainer("postgres:19.0");
    static final String PASSWORD=UUID.randomUUID().toString();
    Connection connection;
    @BeforeAll static void schema() throws Exception {
        POSTGRES.start();
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword()).load().migrate();
        try(var c=admin();var sql=c.createStatement()) {
            // Exercise the actual deployment script, including safe repeat application.
            String script=Files.readString(Path.of("justbaf-deployment/postgres/control-plane-role.sql"));
            sql.execute(script);sql.execute(script);
            sql.execute("create role baf_bootstrap_test_login login nosuperuser nobypassrls password '"+PASSWORD+"'");
            sql.execute("grant baf_control_executor to baf_bootstrap_test_login");
            sql.execute("create role baf_bootstrap_ordinary login nosuperuser nobypassrls password '"+PASSWORD+"'");
        }
    }
    static Connection admin() throws SQLException {return DriverManager.getConnection(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());}
    static Connection restricted() throws SQLException {return DriverManager.getConnection(POSTGRES.getJdbcUrl(),"baf_bootstrap_test_login",PASSWORD);}
    @BeforeEach void approved() throws Exception {
        try(var c=admin();var sql=c.createStatement()) {
            // Fixture-only reset in a disposable container; never an application operation.
            sql.execute("truncate baf_administration_audit,baf_administration_receipt,baf_bootstrap_control,baf_platform_entitlement cascade");
            sql.execute("insert into baf_bootstrap_control(singleton,state,approved_issuer,approved_subject,approved_by,expires_at) values (true,'READY','https://issuer.invalid','operator','deployment-ticket-123',now()+interval '10 minutes')");
        }
        connection=restricted();
    }
    @AfterEach void close() throws Exception {connection.close();}
    @AfterAll static void stop() {POSTGRES.stop();}
    PlatformBootstrap.Result consume(Connection c,UUID key,String subject) throws SQLException {
        try(var sql=c.prepareStatement("select * from public.baf_consume_platform_bootstrap(?,?,?)")) {
            sql.setString(1,"https://issuer.invalid");sql.setString(2,subject);sql.setObject(3,key);
            try(var rows=sql.executeQuery()) {rows.next();return new PlatformBootstrap.Result(rows.getObject(1,UUID.class),rows.getBoolean(2));}
        }
    }
    long count(String table) throws Exception {
        try(var c=admin();var sql=c.createStatement();var rows=sql.executeQuery("select count(*) from "+table)) {rows.next();return rows.getLong(1);}
    }
    @Test void consumptionAndReplayAreAtomicAndAttributed() throws Exception {
        UUID key=UUID.randomUUID();var first=consume(connection,key,"operator");var second=consume(connection,key,"operator");
        assertThat(first.replayed()).isFalse();assertThat(second.replayed()).isTrue();assertThat(second.entitlementId()).isEqualTo(first.entitlementId());
        assertThat(count("baf_platform_entitlement")).isOne();assertThat(count("baf_administration_receipt")).isOne();assertThat(count("baf_administration_audit")).isOne();
        try(var c=admin();var sql=c.createStatement();var rows=sql.executeQuery("select issuer,subject,approval_reference from baf_administration_audit")) {
            rows.next();assertThat(rows.getString(1)).isEqualTo("https://issuer.invalid");assertThat(rows.getString(2)).isEqualTo("operator");assertThat(rows.getString(3)).isEqualTo("deployment-ticket-123");
        }
    }
    @Test void wrongIdentityAndExpiredApprovalCreateNothing() throws Exception {
        assertThatThrownBy(() -> consume(connection,UUID.randomUUID(),"stranger")).isInstanceOf(SQLException.class).extracting(e -> ((SQLException)e).getSQLState()).isEqualTo("42501");
        try(var c=admin();var sql=c.createStatement()) {sql.execute("update baf_bootstrap_control set expires_at=now()-interval '1 minute'");}
        assertThatThrownBy(() -> consume(connection,UUID.randomUUID(),"operator")).isInstanceOf(SQLException.class).extracting(e -> ((SQLException)e).getSQLState()).isEqualTo("55000");
        assertThat(count("baf_platform_entitlement")).isZero();assertThat(count("baf_administration_audit")).isZero();
    }
    @Test void transactionRollbackPreservesUnconsumedApprovalAndNoEvidence() throws Exception {
        connection.setAutoCommit(false);consume(connection,UUID.randomUUID(),"operator");connection.rollback();
        assertThat(count("baf_platform_entitlement")).isZero();assertThat(count("baf_administration_receipt")).isZero();assertThat(count("baf_administration_audit")).isZero();
    }
    @Test void differentCommandsRacingHaveExactlyOneWinner() throws Exception {
        try(var pool=Executors.newFixedThreadPool(2)) {
            var start=new CountDownLatch(1);
            Callable<Boolean> task=() -> {try(var c=restricted()) {start.await();try {consume(c,UUID.randomUUID(),"operator");return true;}catch(SQLException e) {if (!"55000".equals(e.getSQLState())) throw e;return false;}}};
            var a=pool.submit(task);var b=pool.submit(task);start.countDown();
            assertThat(List.of(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS))).containsExactlyInAnyOrder(true,false);
        }
        assertThat(count("baf_platform_entitlement")).isOne();assertThat(count("baf_administration_audit")).isOne();
    }
    @Test void directTablesOwnerRoleAndPublicExecutionAreDenied() throws Exception {
        assertThatThrownBy(() -> connection.createStatement().execute("insert into baf_platform_entitlement(id,issuer,subject,status,provenance) values (gen_random_uuid(),'foreign','attacker','ACTIVE','self')")).isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> connection.createStatement().execute("set role baf_control_owner")).isInstanceOf(SQLException.class);
        try(var c=DriverManager.getConnection(POSTGRES.getJdbcUrl(),"baf_bootstrap_ordinary",PASSWORD)) {
            assertThatThrownBy(() -> consume(c,UUID.randomUUID(),"operator")).isInstanceOf(SQLException.class).extracting(e -> ((SQLException)e).getSQLState()).isEqualTo("42501");
        }
    }
    @Test void consumedBootstrapAndEvidenceCannotBeReopenedOrEdited() throws Exception {
        consume(connection,UUID.randomUUID(),"operator");
        try(var c=admin();var sql=c.createStatement()) {
            assertThatThrownBy(() -> sql.execute("update baf_bootstrap_control set state='READY',consumed_at=null,entitlement_id=null")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> sql.execute("delete from baf_administration_audit")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> sql.execute("update baf_administration_receipt set operation='PLATFORM_BOOTSTRAP'")).isInstanceOf(SQLException.class);
        }
    }
    @Test void serviceRejectsPrivilegedConnectionEvenWhenSqlFunctionsExist() throws Exception {
        var settings=new BootstrapSettings(true,POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword(),Set.of("urn:test:mfa"),300);
        var service=new ControlledPlatformBootstrap(settings,mock(IamEligibility.class),true);
        var actor=new PlatformBootstrap.Principal(new ActorIdentity("https://issuer.invalid","operator"),true,"urn:test:mfa",Instant.now());
        assertThatThrownBy(() -> service.readiness(actor)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("503");
        assertThat(count("baf_platform_entitlement")).isZero();
    }
    @Test void actualServiceUsesRestrictedCredentialAndLivePreflight() {
        var settings=new BootstrapSettings(true,POSTGRES.getJdbcUrl(),"baf_bootstrap_test_login",PASSWORD,Set.of("urn:test:mfa"),300);
        var iam=mock(IamEligibility.class);var service=new ControlledPlatformBootstrap(settings,iam,true);
        var actor=new PlatformBootstrap.Principal(new ActorIdentity("https://issuer.invalid","operator"),true,"urn:test:mfa",Instant.now());
        assertThat(service.readiness(actor).state()).isEqualTo("READY");
        var result=service.consume(actor,UUID.randomUUID());assertThat(result.entitlementId()).isNotNull();
        verify(iam).requirePlatformAdministrator(actor.identity());assertThat(service.readiness(actor).state()).isEqualTo("CONSUMED");
    }
}
