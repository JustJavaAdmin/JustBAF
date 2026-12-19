package com.justjava.justbaf.administration.application;

import com.justjava.justbaf.administration.api.PlatformBootstrap;
import com.justjava.justbaf.identity.api.IamEligibility;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
public class ControlledPlatformBootstrap implements PlatformBootstrap {
    private final BootstrapSettings settings;
    private final IamEligibility iam;
    private final boolean administrationEnabled;
    private final DriverManagerDataSource control;
    private final Clock clock;
    public ControlledPlatformBootstrap(BootstrapSettings settings,IamEligibility iam,
            @Value("${justbaf.administration.enabled:false}") boolean administrationEnabled) {
        this(settings,iam,administrationEnabled,Clock.systemUTC());
    }
    ControlledPlatformBootstrap(BootstrapSettings settings,IamEligibility iam,boolean administrationEnabled,Clock clock) {
        this.settings=settings; this.iam=iam; this.administrationEnabled=administrationEnabled; this.clock=clock;
        control=settings.enabled()?new DriverManagerDataSource(settings.jdbcUrl(),settings.username(),settings.password()):null;
    }
    private boolean authenticated(Principal actor) {
        Instant now=clock.instant();
        return actor!=null && actor.platformEligible() && actor.identity()!=null && settings.acceptedAcr().contains(actor.acr())
            && actor.authenticatedAt()!=null && !actor.authenticatedAt().isAfter(now)
            && actor.authenticatedAt().plusSeconds(settings.maxAuthenticationAgeSeconds()).isAfter(now);
    }
    @Override public Readiness readiness(Principal actor) {
        if (!administrationEnabled || !settings.enabled()) return new Readiness("DISABLED");
        if (!authenticated(actor)) return new Readiness("RECENT_MFA_REQUIRED");
        try(var c=connection();var sql=c.prepareStatement("select public.baf_bootstrap_readiness(?,?)")) {
            sql.setString(1,actor.identity().issuer());sql.setString(2,actor.identity().subject());
            try(var rows=sql.executeQuery()) {rows.next();return new Readiness(rows.getString(1));}
        } catch(SQLException error) {throw unavailable();}
    }
    @Override public Result consume(Principal actor,UUID commandKey) {
        if (!administrationEnabled || !settings.enabled() || !authenticated(actor))
            throw new AccessDeniedException("Bootstrap requires enabled setup, platform eligibility and recent configured MFA");
        if (commandKey==null) throw new IllegalArgumentException("A command key is required");
        // Remote authorization is completed before opening a DB connection or taking its singleton lock.
        iam.requirePlatformAdministrator(actor.identity());
        try(var c=connection()) {
            c.setAutoCommit(false);
            try(var sql=c.prepareStatement("select entitlement_id,replayed from public.baf_consume_platform_bootstrap(?,?,?)")) {
                sql.setString(1,actor.identity().issuer());sql.setString(2,actor.identity().subject());sql.setObject(3,commandKey);
                try(var rows=sql.executeQuery()) { rows.next();var result=new Result(rows.getObject(1,UUID.class),rows.getBoolean(2));c.commit();return result; }
            } catch(SQLException error) {c.rollback();throw error;}
        } catch(SQLException error) {
            if ("42501".equals(error.getSQLState())) throw new AccessDeniedException("Bootstrap is not approved for this identity");
            if ("55000".equals(error.getSQLState())) throw new ResponseStatusException(HttpStatus.CONFLICT,"Bootstrap is unavailable, expired or already consumed. Review setup status.");
            throw unavailable();
        }
    }
    private Connection connection() throws SQLException {
        Connection c=control.getConnection();
        try(var sql=c.createStatement();var rows=sql.executeQuery("""
            select not r.rolsuper and not r.rolbypassrls and not r.rolcreatedb and not r.rolcreaterole
              and pg_has_role(current_user,'baf_control_executor','MEMBER')
              and not pg_has_role(current_user,'baf_control_owner','MEMBER')
              and not has_schema_privilege(current_user,'public','CREATE')
              and not has_table_privilege(current_user,'public.baf_platform_entitlement','INSERT,UPDATE,DELETE,TRUNCATE')
              and not has_table_privilege(current_user,'public.baf_bootstrap_control','INSERT,UPDATE,DELETE,TRUNCATE')
            from pg_roles r where r.rolname=current_user
            """)) {
            if (!rows.next() || !rows.getBoolean(1)) throw new SQLException("Unsafe control-plane credential","42501");
            return c;
        } catch(SQLException error) {c.close();throw error;}
    }
    private ResponseStatusException unavailable() {return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Bootstrap database is unavailable or its restricted role is not configured. No successful result was confirmed; retry with the same command key.");}
}
