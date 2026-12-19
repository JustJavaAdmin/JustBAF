package com.justjava.justbaf;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

/** Isolated migration/RLS gate: never connects to the configured application database. */
class AdministrationIsolationIT {
    static final PostgreSQLContainer POSTGRES=new PostgreSQLContainer("postgres:19.0");
    static final UUID TENANT_A=UUID.randomUUID(),TENANT_B=UUID.randomUUID();
    Connection connection;
    @BeforeAll static void schema() throws Exception {
        POSTGRES.start();
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword()).load().migrate();
        try(var c=DriverManager.getConnection(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());var sql=c.createStatement()) {
            sql.execute("create role baf_access_test nologin nosuperuser nobypassrls");
            sql.execute("grant usage on schema public to baf_access_test");
            sql.execute("grant select,insert,update,delete on baf_platform_entitlement,baf_tenant_administrator to baf_access_test");
            sql.execute("insert into baf_tenant(id,tenant_key,name,status) values ('"+TENANT_A+"','admin-a','Admin A','ACTIVE'),('"+TENANT_B+"','admin-b','Admin B','ACTIVE')");
            sql.execute("insert into baf_platform_entitlement(id,issuer,subject,status,provenance) values ('"+UUID.randomUUID()+"','https://issuer.invalid','root','ACTIVE','isolated test')");
            sql.execute("insert into baf_tenant_administrator(id,tenant_id,issuer,subject,status,provenance) values ('"+UUID.randomUUID()+"','"+TENANT_A+"','https://issuer.invalid','alice','ACTIVE','isolated test'),('"+UUID.randomUUID()+"','"+TENANT_B+"','https://issuer.invalid','bob','ACTIVE','isolated test')");
        }
    }
    @BeforeEach void runtime() throws Exception {
        connection=DriverManager.getConnection(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());
        connection.setAutoCommit(false);
        connection.createStatement().execute("set local role baf_access_test");
    }
    @AfterEach void rollback() throws Exception { connection.rollback();connection.close(); }
    @AfterAll static void stop() { POSTGRES.stop(); }
    void identity(String issuer,String subject) throws Exception {
        try(var sql=connection.prepareStatement("select set_config('baf.issuer',?,true),set_config('baf.subject',?,true)")) {
            sql.setString(1,issuer);sql.setString(2,subject);sql.execute();
        }
    }
    int count(String table) throws Exception {
        try(var sql=connection.createStatement();var rows=sql.executeQuery("select count(*) from "+table)) {rows.next();return rows.getInt(1);}
    }
    @Test void noIdentitySeesNoEntitlements() throws Exception {
        assertThat(count("baf_platform_entitlement")).isZero();assertThat(count("baf_tenant_administrator")).isZero();
    }
    @Test void identitySeesOnlyOwnTenantAssignment() throws Exception {
        identity("https://issuer.invalid","alice");
        assertThat(count("baf_tenant_administrator")).isOne();assertThat(count("baf_platform_entitlement")).isZero();
        try(var sql=connection.createStatement();var rows=sql.executeQuery("select tenant_id from baf_tenant_administrator")) {rows.next();assertThat(rows.getObject(1,UUID.class)).isEqualTo(TENANT_A);}
    }
    @Test void matchingSubjectFromForeignIssuerSeesNothing() throws Exception {
        identity("https://foreign.invalid","alice");assertThat(count("baf_tenant_administrator")).isZero();
    }
    @Test void tenantGucCannotExposeAnotherAssignment() throws Exception {
        identity("https://issuer.invalid","alice");
        connection.createStatement().execute("select set_config('baf.tenant_id','"+TENANT_B+"',true)");
        assertThat(count("baf_tenant_administrator")).isOne();
    }
    @Test void eligibleIdentityCannotInsertPlatformEntitlement() throws Exception {
        identity("https://issuer.invalid","alice");
        assertThatThrownBy(() -> connection.createStatement().execute("insert into baf_platform_entitlement(id,issuer,subject,status,provenance) values ('"+UUID.randomUUID()+"','https://issuer.invalid','alice','ACTIVE','self elevation')"))
            .isInstanceOf(SQLException.class).hasMessageContaining("row-level security");
    }
    @Test void evenRootCannotModifyEntitlementThroughRuntimeRole() throws Exception {
        identity("https://issuer.invalid","root");assertThat(count("baf_platform_entitlement")).isOne();
        assertThat(connection.createStatement().executeUpdate("update baf_platform_entitlement set status='REVOKED'")).isZero();
        assertThat(connection.createStatement().executeUpdate("delete from baf_platform_entitlement")).isZero();
    }
}
