package com.justjava.justbaf.identity.application;

import com.justjava.justbaf.identity.api.IdentityProvisioner;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.*;
import org.springframework.web.client.*;
import java.util.*;

@Service
public class KeycloakProvisioner implements IdentityProvisioner {
 private final ManagedUserGroup managedUsers;
 private final KeycloakEligibility transport,reader;private final InvitationSettings invitations;
 public KeycloakProvisioner(KeycloakEligibility transport,InvitationSettings invitations) {this.reader=transport;this.transport=transport;this.invitations=invitations;this.managedUsers=null;}
 @org.springframework.beans.factory.annotation.Autowired
 public KeycloakProvisioner(KeycloakEligibility reader,InvitationSettings invitations,ProvisioningClientSettings writer) {
  this.reader=reader;this.invitations=invitations;
  if(writer.enabled() && (!Objects.equals(writer.issuer(),reader.configuration().issuer())||!Objects.equals(writer.applicationClientUuid(),reader.configuration().applicationClientUuid())))
   throw new IllegalArgumentException("Read and provisioning clients must use the same trusted issuer/application client");
  transport=writer.enabled()?new KeycloakEligibility(new KeycloakAdminSettings(true,writer.issuer(),writer.clientId(),writer.clientSecret(),writer.applicationClientUuid(),writer.allowLoopbackHttp())):null;
  managedUsers=writer.managedUsersGroupId()==null?null:new ManagedUserGroup(reader,writer.managedUsersGroupId());
  if(writer.enabled() && managedUsers!=null) {
   org.slf4j.LoggerFactory.getLogger(KeycloakProvisioner.class)
     .info("Keycloak account creation configured for managed group {}",writer.managedUsersGroupId());
  }
 }
 @Override public String issuer() {return reader.configuration().issuer();}
 private String token() {if(!invitations.enabled()||transport==null) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Identity invitations are disabled");return transport.serviceToken();}
 @Override public List<Candidate> directory(String email) {
  try {return queryDirectory(email);}catch(RestClientException unavailable) {throw new org.springframework.web.server.ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Identity directory could not be verified");}
 }
 private String readToken() {if(!invitations.enabled())throw new org.springframework.web.server.ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Identity onboarding is disabled");return reader.serviceToken();}
 private List<?> exactEmailMatches(String email) {
  if(email==null || email.length()>254 || !email.contains("@")) throw new IllegalArgumentException("An exact email address is required");
  String bearer=readToken();List<?> users=reader.admin().get().uri(b -> b.pathSegment("users").queryParam("email","{contact}").queryParam("exact",true).queryParam("max",20).build(email)).headers(h -> h.setBearerAuth(bearer)).retrieve().body(List.class);
  if(users==null)throw new RestClientException("Empty directory response");
  return users;
 }
 private List<Candidate> queryDirectory(String email) {
  return exactEmailMatches(email).stream().filter(u -> u instanceof Map<?,?> m && Boolean.TRUE.equals(m.get("enabled")) && m.get("serviceAccountClientId")==null && email.equalsIgnoreCase(String.valueOf(m.get("email"))))
   .map(u -> {var m=(Map<?,?>)u;return new Candidate(String.valueOf(m.get("id")),String.valueOf(m.get("username")),String.valueOf(m.get("email")));}).toList();
 }
 @Override public Account account(ActorIdentity actor) {
  Map<?,?> user=reader.user(actor,readToken());Object actions=user.get("requiredActions");
  return new Account(actor.issuer(),actor.subject(),String.valueOf(user.get("email")),Boolean.TRUE.equals(user.get("emailVerified")),actions instanceof List<?> list?list.stream().map(String::valueOf).toList():List.of());
 }
 @Override public void requireTenantAdministrator(ActorIdentity actor,String groupId) {reader.requireTenantRole(actor,groupId);}
 private List<?> operationAccounts(String username,String bearer) {
  List<?> accounts=transport.admin().get().uri(b -> b.pathSegment("users").queryParam("username",username).queryParam("exact",true).queryParam("briefRepresentation",false).queryParam("max",2).build()).headers(h -> h.setBearerAuth(bearer)).retrieve().body(List.class);
  if(accounts==null)throw new RestClientException("Empty operation account lookup");
  return accounts;
 }
 @Override public Prepared prepare(UUID operation,UUID tenant,String name,String email,boolean administrator,String selectedSubject) {
  String bearer=token(),subject=selectedSubject;
  if(subject!=null && !subject.isBlank()) {
   Map<?,?> user=transport.user(new ActorIdentity(transport.configuration().issuer(),subject),bearer);
   if(!email.equalsIgnoreCase(String.valueOf(user.get("email")))) throw new IllegalArgumentException("Selected identity email does not match reviewed contact");
  } else {
   String username="justbaf-"+operation;
   List<?> existing=operationAccounts(username,bearer);
   String readerToken=managedUsers==null?null:readToken();
   if(managedUsers!=null)managedUsers.verifyConfiguration(readerToken);
   if(existing.isEmpty()) {
    if(!exactEmailMatches(email).isEmpty()) throw new IllegalArgumentException("Existing identities require explicit directory selection; email is not an identity key");
    var body=new LinkedHashMap<String,Object>();body.put("username",username);body.put("enabled",true);body.put("email",email);body.put("firstName",name);body.put("emailVerified",false);
    if(managedUsers!=null)body.put("groups",List.of(ManagedUserGroup.PATH));
    body.put("attributes",Map.of("justbafOperation",List.of(operation.toString())));body.put("requiredActions",administrator?List.of("VERIFY_EMAIL","UPDATE_PASSWORD","CONFIGURE_TOTP"):List.of("VERIFY_EMAIL","UPDATE_PASSWORD"));
    try {transport.admin().post().uri("/users").headers(h -> h.setBearerAuth(bearer)).body(body).retrieve().toBodilessEntity();}
    catch(HttpClientErrorException.Conflict duplicate) { /* Reconcile by owned deterministic username, never by email. */ }
    existing=operationAccounts(username,bearer);
   }
   if(existing.size()!=1 || !(existing.getFirst() instanceof Map<?,?> user) || !username.equals(user.get("username"))
      || !(user.get("id") instanceof String userId) || userId.isBlank() || !(user.get("attributes") instanceof Map<?,?> attrs)
      || !List.of(operation.toString()).equals(attrs.get("justbafOperation"))) throw new IllegalArgumentException("Provisioned identity ownership could not be reconciled");
   if(!email.equalsIgnoreCase(String.valueOf(user.get("email")))) throw new IllegalArgumentException("Owned identity contact drift requires reconciliation");
   subject=userId;transport.user(new ActorIdentity(transport.configuration().issuer(),subject),bearer);
   if(managedUsers!=null)managedUsers.verifyMembership(subject,readerToken);
  }
  String group=null;
  if(administrator) {
   String groupName="justbaf-tenant-"+tenant+"-admins";
   List<?> groups=transport.admin().get().uri(b -> b.pathSegment("groups").queryParam("search",groupName).queryParam("exact",true).queryParam("briefRepresentation",false).queryParam("max",20).build()).headers(h -> h.setBearerAuth(bearer)).retrieve().body(List.class);
   if(groups==null || groups.isEmpty()) {
    try {transport.admin().post().uri("/groups").headers(h -> h.setBearerAuth(bearer)).body(Map.of("name",groupName,"attributes",Map.of("justbafTenant",List.of(tenant.toString())))).retrieve().toBodilessEntity();}
    catch(HttpClientErrorException.Conflict duplicate) {}
    groups=transport.admin().get().uri(b -> b.pathSegment("groups").queryParam("search",groupName).queryParam("exact",true).queryParam("briefRepresentation",false).queryParam("max",20).build()).headers(h -> h.setBearerAuth(bearer)).retrieve().body(List.class);
   }
   if(groups==null || groups.size()!=1 || !(groups.getFirst() instanceof Map<?,?> g) || !(g.get("attributes") instanceof Map<?,?> attrs)
      || !(attrs.get("justbafTenant") instanceof List<?> owners) || !owners.contains(tenant.toString()) || !groupName.equals(g.get("name"))) throw new IllegalArgumentException("Tenant group ownership drift requires reconciliation");
   group=String.valueOf(g.get("id"));final String groupId=group;
   Map<?,?> role=transport.admin().get().uri(b -> b.pathSegment("clients",transport.configuration().applicationClientUuid(),"roles","justbaf-tenant-admin").build()).headers(h -> h.setBearerAuth(bearer)).retrieve().body(Map.class);
   if(role==null) throw new IllegalArgumentException("Tenant-admin client role missing");
   transport.admin().post().uri(b -> b.pathSegment("groups",groupId,"role-mappings","clients",transport.configuration().applicationClientUuid()).build()).headers(h -> h.setBearerAuth(bearer)).body(List.of(role)).retrieve().toBodilessEntity();
   final String userId=subject;
   transport.admin().put().uri(b -> b.pathSegment("users",userId,"groups",groupId).build()).headers(h -> h.setBearerAuth(bearer)).retrieve().toBodilessEntity();
  }
  return new Prepared(transport.configuration().issuer(),subject,group);
 }
 @Override public void sendInvitation(Prepared identity,boolean administrator) {
  String bearer=token();
  transport.admin().put().uri(b -> b.pathSegment("users",identity.subject(),"execute-actions-email").queryParam("client_id",invitations.applicationClientId())
   .queryParam("redirect_uri",invitations.redirectUri()).queryParam("lifespan",604800).build()).headers(h -> h.setBearerAuth(bearer))
   .body(administrator?List.of("VERIFY_EMAIL","CONFIGURE_TOTP"):List.of("VERIFY_EMAIL")).retrieve().toBodilessEntity();
 }
 @Override public void ensureGroup(String subject,String groupId) {
  if(subject==null||groupId==null)throw new IllegalArgumentException("Bound identity/group required");String bearer=token();transport.user(new ActorIdentity(transport.configuration().issuer(),subject),bearer);
  transport.admin().put().uri(b -> b.pathSegment("users",subject,"groups",groupId).build()).headers(h -> h.setBearerAuth(bearer)).retrieve().toBodilessEntity();
 }
 @Override public void removeGroup(String subject,String groupId) {
  if(subject==null || groupId==null) throw new IllegalArgumentException("Bound identity/group required");String bearer=token();
  try {transport.admin().delete().uri(b -> b.pathSegment("users",subject,"groups",groupId).build()).headers(h -> h.setBearerAuth(bearer)).retrieve().toBodilessEntity();}
  catch(HttpClientErrorException.NotFound absent) {}
 }
}
