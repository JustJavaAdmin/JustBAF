package com.justjava.justbaf.administration.application;

import com.justjava.justbaf.administration.api.*;
import com.justjava.justbaf.identity.api.IamEligibility;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;
import java.sql.*;
import java.time.*;
import java.util.*;

@Service
public class PlatformTenantService implements PlatformTenants {
    private static final JsonMapper JSON=JsonMapper.builder().build();
    private final ControlPlaneSettings settings;private final IamEligibility iam;private final boolean administrationEnabled;
    private final ControlPlaneDatabase database;
    public PlatformTenantService(ControlPlaneSettings settings,IamEligibility iam,@Value("${justbaf.administration.enabled:false}") boolean enabled) {
        this.settings=settings;this.iam=iam;this.administrationEnabled=enabled;
        database=settings.enabled()?new ControlPlaneDatabase(settings.jdbcUrl(),settings.username(),settings.password(),List.of(
            "public.baf_create_tenant_setup(text,text,uuid,jsonb)","public.baf_search_platform_tenants(text,text,text,text,timestamptz,uuid,integer)","public.baf_platform_tenant_detail(text,text,uuid)")):null;
    }
    @Override public boolean enabled() {return administrationEnabled && settings.enabled();}
    private void authorize(PlatformBootstrap.Principal actor) {
        Instant now=Instant.now();
        if (!enabled() || actor==null || !actor.platformEligible() || actor.identity()==null || actor.acr()==null || !settings.acceptedAcr().contains(actor.acr())
            || actor.authenticatedAt()==null || actor.authenticatedAt().isAfter(now) || !actor.authenticatedAt().plusSeconds(settings.maxAuthenticationAgeSeconds()).isAfter(now))
            throw new AccessDeniedException("Platform administration requires enabled control-plane access and recent qualified MFA");
        // Also applies to inventory/details: no stale token-only administrative read authorization.
        iam.requirePlatformAdministrator(actor.identity());
    }
    private static String text(String value,int max,String label) {
        if (value==null || value.strip().isEmpty() || value.strip().length()>max) throw new IllegalArgumentException(label+" is required and must be at most "+max+" characters");
        return value.strip();
    }
    @Override public Create validate(Create c) {
        if (c==null || c.commandKey()==null) throw new IllegalArgumentException("A command key is required");
        String key=text(c.tenantKey(),80,"Tenant key").toLowerCase(Locale.ROOT),code=text(c.organizationCode(),80,"Organization code").toUpperCase(Locale.ROOT);
        if (!key.matches("[a-z][a-z0-9-]{2,79}") || !code.matches("[A-Z][A-Z0-9_-]{1,79}")) throw new IllegalArgumentException("Use a 3-80 character tenant key and a 2-80 character organization code, starting with a letter");
        String zone=text(c.timeZone(),100,"Time zone"),currency=text(c.currency(),3,"Currency").toUpperCase(Locale.ROOT),email=text(c.administratorEmail(),254,"Administrator email");
        if (!ZoneId.getAvailableZoneIds().contains(zone)) throw new IllegalArgumentException("Select a supported named time zone");
        try {Currency.getInstance(currency);}catch(IllegalArgumentException e) {throw new IllegalArgumentException("Select a supported ISO currency");}
        if (!email.matches("[^\\s@]+@[^\\s@]+[.][^\\s@]+")) throw new IllegalArgumentException("Enter a valid administrator email address");
        return new Create(c.commandKey(),key,text(c.tenantName(),160,"Tenant name"),code,text(c.organizationName(),160,"Organization name"),zone,currency,
            text(c.administratorName(),160,"Administrator name"),email,text(c.reason(),1000,"Setup reason"));
    }
    @Override public Created create(PlatformBootstrap.Principal actor,Create command) {
        Create c=validate(command);authorize(actor);
        Map<String,String> payload=new LinkedHashMap<>();payload.put("tenantKey",c.tenantKey());payload.put("tenantName",c.tenantName());payload.put("organizationCode",c.organizationCode());
        payload.put("organizationName",c.organizationName());payload.put("timeZone",c.timeZone());payload.put("currency",c.currency());payload.put("administratorName",c.administratorName());payload.put("administratorEmail",c.administratorEmail());payload.put("reason",c.reason());
        try(var connection=database.open()) {
            ControlPlaneDatabase.begin(connection);
            try(var sql=connection.prepareStatement("select * from public.baf_create_tenant_setup(?,?,?,?::jsonb)")) {
                sql.setString(1,actor.identity().issuer());sql.setString(2,actor.identity().subject());sql.setObject(3,c.commandKey());sql.setString(4,JSON.writeValueAsString(payload));
                try(var rows=sql.executeQuery()) {rows.next();var result=new Created(rows.getObject(1,UUID.class),rows.getObject(2,UUID.class),rows.getBoolean(3));connection.commit();return result;}
            } catch(SQLException error) {connection.rollback();throw error;}
        } catch(SQLException error) {throw translate(error);}
    }
    private Tenant tenant(ResultSet rows) throws SQLException {
        return new Tenant(rows.getObject("id",UUID.class),rows.getString("tenant_key"),rows.getString("name"),rows.getString("status"),rows.getLong("revision"),
            rows.getTimestamp("created_at").toInstant(),rows.getObject("setup_id",UUID.class),rows.getString("setup_state"));
    }
    @Override public Page search(PlatformBootstrap.Principal actor,String query,String status,Instant before,UUID beforeId,int limit) {
        if (query!=null && query.length()>160 || limit<1 || limit>50 || (before==null)!=(beforeId==null)
            || status!=null && !Set.of("PROVISIONING","ACTIVE","SUSPENDED","OFFBOARDING","ARCHIVED").contains(status)) throw new IllegalArgumentException("Invalid tenant inventory filters");
        authorize(actor);
        try(var c=database.open();var sql=c.prepareStatement("select * from public.baf_search_platform_tenants(?,?,?,?,?,?,?)")) {
            sql.setString(1,actor.identity().issuer());sql.setString(2,actor.identity().subject());sql.setString(3,query);sql.setString(4,status);
            sql.setTimestamp(5,before==null?null:Timestamp.from(before));sql.setObject(6,beforeId);sql.setInt(7,limit);
            var results=new ArrayList<Tenant>();try(var rows=sql.executeQuery()) {while(rows.next()) results.add(tenant(rows));}
            boolean more=results.size()>limit;if(more) results.removeLast();Tenant last=results.isEmpty()?null:results.getLast();
            return new Page(results,more?last.createdAt():null,more?last.id():null);
        } catch(SQLException error) {throw translate(error);}
    }
    @Override public Detail detail(PlatformBootstrap.Principal actor,UUID id) {
        if(id==null) throw new IllegalArgumentException("A tenant is required");authorize(actor);
        try(var c=database.open();var sql=c.prepareStatement("select * from public.baf_platform_tenant_detail(?,?,?)")) {
            sql.setString(1,actor.identity().issuer());sql.setString(2,actor.identity().subject());sql.setObject(3,id);
            try(var rows=sql.executeQuery()) {
                if(!rows.next()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Tenant is unavailable");
                return new Detail(tenant(rows),rows.getString("organization_name"),rows.getString("organization_code"),rows.getString("time_zone"),rows.getString("currency"),rows.getString("administrator_name"),rows.getString("administrator_email"));
            }
        } catch(SQLException error) {throw translate(error);}
    }
    private RuntimeException translate(SQLException error) {
        if ("42501".equals(error.getSQLState())) return new AccessDeniedException("An active platform entitlement is required");
        if ("23505".equals(error.getSQLState()) || "55000".equals(error.getSQLState())) return new ResponseStatusException(HttpStatus.CONFLICT,"The tenant key already exists or this command conflicts with an earlier setup. Review inventory before retrying.");
        if ("22023".equals(error.getSQLState())) return new IllegalArgumentException("Tenant setup or inventory validation failed");
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Tenant setup could not be confirmed. Retain the same command key and review inventory before retrying.");
    }
}
