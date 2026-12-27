package com.justjava.justbaf.administration.application;

import com.justjava.justbaf.administration.api.TenantOnboarding;
import com.justjava.justbaf.identity.api.*;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;
import java.sql.*;
import java.time.Instant;
import java.util.*;

@Service
public class TenantOnboardingService implements TenantOnboarding {
 private static final JsonMapper JSON=JsonMapper.builder().build();
 private final ControlPlaneSettings settings;private final boolean administration;private final IamEligibility iam;private final IdentityProvisioner identities;private final ControlPlaneDatabase database;
 public TenantOnboardingService(ControlPlaneSettings settings,@Value("${justbaf.administration.enabled:false}") boolean administration,IamEligibility iam,IdentityProvisioner identities) {
  this.settings=settings;this.administration=administration;this.iam=iam;this.identities=identities;
  database=settings.enabled()?new ControlPlaneDatabase(settings.jdbcUrl(),settings.username(),settings.password(),List.of("public.baf_onboarding_snapshot(text,text,boolean,uuid)",
   "public.baf_onboarding_command(text,text,boolean,uuid,uuid,bigint,text,jsonb)","public.baf_my_invitations(text,text)","public.baf_accept_invitation(text,text,uuid,uuid)")):null;
 }
 @Override public boolean enabled() {return administration&&settings.enabled();}
 private void requireEnabled(Actor actor) {if(!enabled()||actor==null||actor.identity()==null) throw new AccessDeniedException("Onboarding is disabled or identity unavailable");}
 private void mfa(Actor actor) {
  Instant now=Instant.now();if(actor.acr()==null||!settings.acceptedAcr().contains(actor.acr())||actor.authenticatedAt()==null||actor.authenticatedAt().isAfter(now)||!actor.authenticatedAt().plusSeconds(settings.maxAuthenticationAgeSeconds()).isAfter(now))
   throw new AccessDeniedException("Recent qualified administrative MFA required");
 }
 private Map<String,Object> authorize(Actor actor,UUID tenant) {
  requireEnabled(actor);mfa(actor);
  if(!actor.platform()&&!actor.tenantAdministrator()) throw new AccessDeniedException("Administrator eligibility required");
  if(actor.platform()) iam.requirePlatformAdministrator(actor.identity());
  Map<String,Object> state=readSnapshot(actor,tenant);
  if(!actor.platform()) {var binding=map(state.get("binding"));identities.requireTenantAdministrator(actor.identity(),string(binding.get("group_id")));}
  mfa(actor);return state;
 }
 @SuppressWarnings("unchecked") private static Map<String,Object> map(Object value) {return value instanceof Map<?,?>?(Map<String,Object>)value:Map.of();}
 private static String string(Object value) {return value==null?null:String.valueOf(value);}
 @Override public Map<String,Object> records(Actor actor,UUID tenant,String collection,String query,UUID before,int limit) {
  if(limit<1||limit>50||query!=null&&query.length()>160||!Set.of("memberships","invitations","administrators","access","approvals","operations","attempts","audit").contains(collection))throw new IllegalArgumentException("Invalid administration record filters");
  authorize(actor,tenant);
  try(var c=database.open();var sql=c.prepareStatement("select baf_onboarding_records(?,?,?,?,?,?,?,?)")) {
   sql.setString(1,actor.identity().issuer());sql.setString(2,actor.identity().subject());sql.setBoolean(3,actor.platform());sql.setObject(4,tenant);sql.setString(5,collection);sql.setString(6,query);sql.setObject(7,before);sql.setInt(8,limit);return object(sql);
  }catch(SQLException e){throw translate(e);}
 }
 @Override public Map<String,Object> snapshot(Actor actor,UUID tenant) {return authorize(actor,tenant);}
 private Map<String,Object> readSnapshot(Actor actor,UUID tenant) {
  try(var c=database.open();var sql=c.prepareStatement("select baf_onboarding_snapshot(?,?,?,?)")) {sql.setString(1,actor.identity().issuer());sql.setString(2,actor.identity().subject());sql.setBoolean(3,actor.platform());sql.setObject(4,tenant);return object(sql);}
  catch(SQLException e) {throw translate(e);}
 }
 @Override public List<IdentityProvisioner.Candidate> directory(Actor actor,UUID tenant,String email) {authorize(actor,tenant);return identities.directory(email);}
 @Override public Map<String,Object> command(Actor actor,UUID tenant,Command command) {
  if(command==null||command.commandKey()==null||command.action()==null||command.payload()==null||command.payload().size()>10) throw new IllegalArgumentException("A typed administration command is required");
  if(command.payload().values().stream().anyMatch(v -> v!=null && !(v instanceof String) && !(v instanceof Number) && !(v instanceof Boolean)))throw new IllegalArgumentException("Only scalar administration fields are accepted");
  if(!(command.payload().get("reason") instanceof String reason)||reason.isBlank()||reason.length()>1000)throw new IllegalArgumentException("An attributable reason is required");
  if("PROFILE".equals(command.action())) {
   try {java.util.Currency.getInstance(string(command.payload().get("currency")));java.time.ZoneId.of(string(command.payload().get("timeZone")));}
   catch(RuntimeException invalid){throw new IllegalArgumentException("Select a supported time zone and ISO currency");}
  }
  Map<String,Object> state=authorize(actor,tenant);
  // A successful command advances the revision. Let the database replay prior
  // receipts even if provisioning has since created the directory account.
  boolean initial="INITIAL_INVITE".equals(command.action());
  if((initial && actor.platform() || "INVITE".equals(command.action()))
     && map(state.get("tenant")).get("revision") instanceof Number revision
     && revision.longValue()==command.expectedRevision()) {
   String email=string(initial ? map(state.get("setup")).get("administrator_email") : command.payload().get("email"));
   String subject=string(command.payload().get("selectedSubject"));
   var matches=identities.directory(email==null?"":email.strip());
   if(subject==null || subject.isBlank()) {
    if(!matches.isEmpty()) throw new IllegalArgumentException("An account already uses this email. Use Find existing identity and select the matching account.");
   } else if(matches.stream().noneMatch(candidate -> candidate.subject().equals(subject))) {
    throw new IllegalArgumentException("The selected account does not match this email. Search again and select the correct account.");
   }
   mfa(actor);
  }
  if("ACTIVATE".equals(command.action())) {
   Object entries=state.get("invitations");boolean checked=false;
   if(entries instanceof List<?> list) for(Object entry:list) {var invite=map(entry);if(Boolean.TRUE.equals(invite.get("initial"))&&"ACCEPTED".equals(invite.get("state"))) {
    var identity=new ActorIdentity(string(invite.get("bound_issuer")),string(invite.get("bound_subject")));var account=identities.account(identity);
    if(!account.emailVerified()||!account.requiredActions().isEmpty()) throw new AccessDeniedException("Initial administrator onboarding is incomplete");
    identities.requireTenantAdministrator(identity,string(map(state.get("binding")).get("group_id")));checked=true;
   }}
   if(!checked) throw new ResponseStatusException(HttpStatus.CONFLICT,"An accepted, verified initial administrator is required");
  }
  if("REVOKE_ADMINISTRATOR".equals(command.action())) {
   String removed=string(command.payload().get("assignmentId"));boolean replacement=false;
   if(state.get("administrators") instanceof List<?> list) for(Object value:list) {
    var admin=map(value);if("ACTIVE".equals(admin.get("status"))&&!Objects.equals(removed,string(admin.get("id")))) {
     try {var other=new ActorIdentity(string(admin.get("issuer")),string(admin.get("subject")));identities.account(other);identities.requireTenantAdministrator(other,string(map(state.get("binding")).get("group_id")));replacement=true;break;}
     catch(AccessDeniedException unavailable) { /* A disabled/ineligible assignment is not a ready replacement. */ }
    }
   }
   if(!replacement)throw new ResponseStatusException(HttpStatus.CONFLICT,"A verified, currently eligible replacement administrator must be onboarded first");
  }
  try(var c=database.open()) {ControlPlaneDatabase.begin(c);
   try(var sql=c.prepareStatement("select baf_onboarding_command(?,?,?,?,?,?,?,?::jsonb)")) {
    sql.setString(1,actor.identity().issuer());sql.setString(2,actor.identity().subject());sql.setBoolean(3,actor.platform());sql.setObject(4,tenant);sql.setObject(5,command.commandKey());
    sql.setLong(6,command.expectedRevision());sql.setString(7,command.action());sql.setString(8,JSON.writeValueAsString(command.payload()));var result=object(sql);c.commit();return result;
   } catch(SQLException error) {c.rollback();throw error;}
  } catch(SQLException e) {throw translate(e);}
 }
 @Override @SuppressWarnings("unchecked") public List<Map<String,Object>> invitations(Actor actor) {
  requireEnabled(actor);identities.account(actor.identity());
  try(var c=database.open();var sql=c.prepareStatement("select baf_my_invitations(?,?)")) {
   sql.setString(1,actor.identity().issuer());sql.setString(2,actor.identity().subject());try(var rows=sql.executeQuery()) {rows.next();return JSON.readValue(rows.getString(1),List.class);}
  } catch(SQLException e) {throw translate(e);}
 }
 @Override public Map<String,Object> accept(Actor actor,UUID invitation,UUID key) {
  if(key==null||invitation==null) throw new IllegalArgumentException("Invitation and command required");requireEnabled(actor);
  var account=identities.account(actor.identity());if(!account.emailVerified()||!account.requiredActions().isEmpty()) throw new AccessDeniedException("Complete Keycloak identity verification and required actions first");
  Map<String,Object> selected=invitations(actor).stream().filter(v -> invitation.toString().equals(string(v.get("id")))).findFirst().orElseThrow(() -> new AccessDeniedException("Invitation unavailable for this identity"));
  if(!account.email().equalsIgnoreCase(string(selected.get("email"))))throw new AccessDeniedException("Verify the exact invited email on the bound identity before accepting");
  if(Boolean.TRUE.equals(selected.get("administrator"))) {mfa(actor);if(!actor.tenantAdministrator()) throw new AccessDeniedException("Refresh login for tenant administrator eligibility");identities.requireTenantAdministrator(actor.identity(),string(selected.get("groupId")));}
  try(var c=database.open()) {ControlPlaneDatabase.begin(c);
   try(var sql=c.prepareStatement("select baf_accept_invitation(?,?,?,?)")) {sql.setString(1,actor.identity().issuer());sql.setString(2,actor.identity().subject());sql.setObject(3,invitation);sql.setObject(4,key);var result=object(sql);c.commit();return result;}
   catch(SQLException e) {c.rollback();throw e;}
  } catch(SQLException e) {throw translate(e);}
 }
 @SuppressWarnings("unchecked") private Map<String,Object> object(PreparedStatement sql) throws SQLException {try(var rows=sql.executeQuery()) {rows.next();return JSON.readValue(rows.getString(1),Map.class);}}
 private RuntimeException translate(SQLException e) {
  String code=e.getSQLState();if("42501".equals(code)) return new AccessDeniedException("Administrative or invitation access denied");
  if("P0002".equals(code)) return new ResponseStatusException(HttpStatus.NOT_FOUND,"Scoped resource unavailable");
  if("55000".equals(code)||"23505".equals(code)) return new ResponseStatusException(HttpStatus.CONFLICT,"State, quota or revision changed. Review the latest tenant status before retrying with the same command key.");
  if(code!=null&&(code.startsWith("22")||code.equals("23514")||code.equals("23502"))) return new IllegalArgumentException("Administration fields or quota values are invalid");
  return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Administrative outcome could not be confirmed. Retain the same command key and review operation status.");
 }
}
