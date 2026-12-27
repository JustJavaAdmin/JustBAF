package com.justjava.justbaf.administration.application;

import com.justjava.justbaf.identity.api.IdentityProvisioner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import java.sql.*;
import java.util.*;

@Service
public class IdentityProvisioningWorker {
 private static final JsonMapper JSON=JsonMapper.builder().build();private final IdentityWorkerSettings settings;private final IdentityProvisioner identities;private final ControlPlaneDatabase database;
 public IdentityProvisioningWorker(IdentityWorkerSettings settings,IdentityProvisioner identities) {
  this.settings=settings;this.identities=identities;database=settings.enabled()?new ControlPlaneDatabase(settings.jdbcUrl(),settings.username(),settings.password(),List.of(
   "public.baf_claim_identity_work()","public.baf_identity_checkpoint(uuid,uuid,bigint,text,text,text,text)","public.baf_fail_identity_work(uuid,uuid,bigint,text,boolean)"),"baf_identity_worker"):null;
 }
 @Scheduled(fixedDelayString="${justbaf.identity.worker.poll-ms:10000}") public void scheduled() {try {if(!runOnce())reconcileAccounts();}catch(RuntimeException error) {org.slf4j.LoggerFactory.getLogger(getClass()).warn("Identity worker unavailable; review restricted database and IAM readiness");}}
 @SuppressWarnings("unchecked") public boolean runOnce() {
  if(!settings.enabled()) return false;Map<String,Object> op;
  try(var c=database.open();var sql=c.prepareStatement("select baf_claim_identity_work()")) {try(var rows=sql.executeQuery()) {rows.next();String body=rows.getString(1);if(body==null)return false;op=JSON.readValue(body,Map.class);}}
  catch(SQLException error) {throw new IllegalStateException("Identity worker database unavailable");}
  UUID id=UUID.fromString(String.valueOf(op.get("id"))),token=UUID.fromString(String.valueOf(op.get("lease_token")));long fence=((Number)op.get("fence")).longValue();
  boolean sending=false;
  try {
   if("ENSURE_GROUP".equals(op.get("kind"))) {
    if(!checkpoint(id,token,fence,null,"ALLOW_ENSURE"))return true;
    identities.ensureGroup(String.valueOf(op.get("subject")),String.valueOf(op.get("group_id")));checkpoint(id,token,fence,null,"DONE");return true;
   }
   if("REMOVE_GROUP".equals(op.get("kind"))) {
    if(!checkpoint(id,token,fence,null,"ALLOW_REMOVE")) return true;
    identities.removeGroup(String.valueOf(op.get("subject")),String.valueOf(op.get("group_id")));checkpoint(id,token,fence,null,"DONE");return true;
   }
   var invite=(Map<String,Object>)op.get("invitation");boolean administrator=Boolean.TRUE.equals(invite.get("administrator"));IdentityProvisioner.Prepared prepared;
   if("IDENTITY".equals(op.get("stage"))) {
    prepared=identities.prepare(id,UUID.fromString(String.valueOf(op.get("tenant_id"))),String.valueOf(invite.get("name")),String.valueOf(invite.get("email")),administrator,invite.get("selected_subject")==null?null:String.valueOf(invite.get("selected_subject")));
    if(!checkpoint(id,token,fence,prepared,"BOUND")) {lateBinding(id,prepared);return true;}
   } else prepared=new IdentityProvisioner.Prepared(String.valueOf(op.get("issuer")),String.valueOf(op.get("subject")),op.get("group_id")==null?null:String.valueOf(op.get("group_id")));
   if(!checkpoint(id,token,fence,null,"EMAIL_SENDING")) return true;
   sending=true;identities.sendInvitation(prepared,administrator);checkpoint(id,token,fence,null,"DONE");return true;
  } catch(RuntimeException error) {
   try(var c=database.open();var sql=c.prepareStatement("select baf_fail_identity_work(?,?,?,?,?)")) {sql.setObject(1,id);sql.setObject(2,token);sql.setLong(3,fence);sql.setString(4,error instanceof IllegalArgumentException?"RECONCILIATION_REQUIRED":"IAM_UNAVAILABLE");sql.setBoolean(5,sending||error instanceof IllegalArgumentException);sql.execute();}
   catch(SQLException failure) {throw new IllegalStateException("Identity operation outcome requires lease reconciliation");}return true;
  }
 }
 private boolean checkpoint(UUID id,UUID token,long fence,IdentityProvisioner.Prepared prepared,String step) {
  try(var c=database.open();var sql=c.prepareStatement("select baf_identity_checkpoint(?,?,?,?,?,?,?)")) {
   sql.setObject(1,id);sql.setObject(2,token);sql.setLong(3,fence);sql.setString(4,prepared==null?null:prepared.issuer());sql.setString(5,prepared==null?null:prepared.subject());sql.setString(6,prepared==null?null:prepared.groupId());sql.setString(7,step);
   try(var rows=sql.executeQuery()) {rows.next();return rows.getBoolean(1);}
  } catch(SQLException error) {throw new IllegalStateException("Identity checkpoint not confirmed");}
 }

 @SuppressWarnings("unchecked") public void reconcileAccounts() {
  if(!settings.enabled()||identities.issuer()==null)return;
  List<Map<String,Object>> candidates;
  try(var c=database.open();var sql=c.prepareStatement("select baf_identity_reconcile_candidates(?)")) {
   sql.setString(1,identities.issuer());try(var rows=sql.executeQuery()){rows.next();candidates=JSON.readValue(rows.getString(1),List.class);}
  } catch(SQLException e){throw new IllegalStateException("Identity reconciliation database unavailable");}
  for(var candidate:candidates) {
   String issuer=String.valueOf(candidate.get("issuer")),subject=String.valueOf(candidate.get("subject"));boolean active;
   try {identities.account(new com.justjava.justbaf.tenant.api.ActorIdentity(issuer,subject));active=true;}
   catch(org.springframework.security.access.AccessDeniedException disabled) {active=false;}
   catch(RuntimeException unavailable) {continue;} // IAM outages must never disable otherwise authorized staff.
   try(var c=database.open();var sql=c.prepareStatement("select baf_record_identity_state(?,?,?)")) {sql.setString(1,issuer);sql.setString(2,subject);sql.setBoolean(3,active);sql.execute();}
   catch(SQLException e){throw new IllegalStateException("Identity reconciliation result not recorded");}
  }
 }
 private void lateBinding(UUID id,IdentityProvisioner.Prepared prepared) {
  try(var c=database.open();var sql=c.prepareStatement("select baf_record_late_identity(?,?,?,?)")) {sql.setObject(1,id);sql.setString(2,prepared.issuer());sql.setString(3,prepared.subject());sql.setString(4,prepared.groupId());sql.execute();}
  catch(SQLException error) {throw new IllegalStateException("Late IAM binding requires reconciliation");}
 }
}
