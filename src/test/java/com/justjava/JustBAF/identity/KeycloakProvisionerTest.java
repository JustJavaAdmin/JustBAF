package com.justjava.justbaf.identity;
import com.justjava.justbaf.identity.application.*;
import com.justjava.justbaf.identity.api.IdentityProvisioner;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import com.sun.net.httpserver.HttpServer;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.*;
import tools.jackson.databind.json.JsonMapper;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
class KeycloakProvisionerTest {
 HttpServer server;String issuer;KeycloakProvisioner provisioner;Map<String,Map<String,Object>> users;Map<String,Object> group;int emails,roleWrites,groupWrites;boolean failEmail;
 final JsonMapper json=JsonMapper.builder().build();final String client="99999999-0000-4000-8000-000000000001";
 final UUID managedGroupId=UUID.randomUUID();
 final String managedGroupName="justbaf-managed-users";
 boolean rolesOnGroup,missingGroupMembership,unsafeMarker,wrongGroup;
 private Map<String,Object> managedGroup() {
  return Map.of("name",managedGroupName,"path","/"+managedGroupName,"id",wrongGroup?"other":managedGroupId.toString(),"subGroupCount",0);
 }
 private KeycloakProvisioner scopedProvider() {
  return new KeycloakProvisioner(new KeycloakEligibility(new KeycloakAdminSettings(true,issuer,"reader","test-only",client,true)),
    new InvitationSettings(true,"justbaf-web","https://app.example.invalid/onboarding"),
    new ProvisioningClientSettings(true,issuer,"writer","test-only",client,true,managedGroupId));
 }
 @BeforeEach void provider() throws Exception {
  users=new LinkedHashMap<>();server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);issuer="http://127.0.0.1:"+server.getAddress().getPort()+"/realms/qa";
  server.createContext("/",e -> {
   try {
    String path=e.getRequestURI().getPath(),method=e.getRequestMethod();Map<String,String> params=new HashMap<>();
    if(e.getRequestURI().getRawQuery()!=null) for(String part:e.getRequestURI().getRawQuery().split("&")) {var pair=part.split("=",2);params.put(pair[0],URLDecoder.decode(pair.length==2?pair[1]:"",StandardCharsets.UTF_8));}
    Object body=Map.of();int status=200;
    if(path.endsWith("/protocol/openid-connect/token")) body=Map.of("access_token","test-service-token");
    else if(path.endsWith("/groups/"+managedGroupId)) body=managedGroup();
    else if(path.endsWith("/groups/"+managedGroupId+"/role-mappings")) body=rolesOnGroup?Map.of("clientMappings",Map.of("justbaf-web",Map.of())):Map.of();
    else if(path.endsWith("/users/profile")) body=Map.of("attributes",List.of(Map.of("name","justbafOperation","multivalued",true,
      "permissions",Map.of("view",List.of("admin"),"edit",unsafeMarker?List.of("user","admin"):List.of("admin")))));
    else if(path.matches(".*/users/[^/]+/groups")&&method.equals("GET")) body=missingGroupMembership?List.of():List.of(managedGroup());
    else if(path.endsWith("/users")&&method.equals("POST")) {Map<String,Object> u=json.readValue(e.getRequestBody().readAllBytes(),Map.class);String id="user-"+users.size();u.put("id",id);users.put(id,u);status=201;}
    else if(path.endsWith("/users")&&method.equals("GET")) body=users.values().stream().filter(u -> params.containsKey("username")?params.get("username").equals(u.get("username")):params.get("email").equals(u.get("email"))).toList();
    else if(path.endsWith("/groups")&&method.equals("POST")&&!path.contains("/users/")) {group=json.readValue(e.getRequestBody().readAllBytes(),Map.class);group.put("id","owned-group");status=201;}
    else if(path.endsWith("/groups")&&method.equals("GET")&&!path.contains("/users/")) body=group==null?List.of():List.of(group);
    else if(path.contains("/clients/")&&path.endsWith("/roles/justbaf-tenant-admin")) body=Map.of("id","tenant-role","name","justbaf-tenant-admin");
    else if(path.contains("/role-mappings/clients/")&&method.equals("POST")) {roleWrites++;status=204;}
    else if(path.contains("/users/")&&path.contains("/groups/")&&method.equals("PUT")) {groupWrites++;status=204;}
    else if(path.endsWith("/execute-actions-email")) {emails++;status=failEmail?503:204;assertThat(params.get("client_id")).isEqualTo("justbaf-web");assertThat(params.get("redirect_uri")).isEqualTo("https://app.example.invalid/onboarding");}
    else if(path.matches(".*/users/[^/]+")&&method.equals("GET")) {String id=path.substring(path.lastIndexOf('/')+1);body=users.get(id);if(body==null)status=404;}
    else {status=404;}
    e.getResponseHeaders().add("Content-Type","application/json");byte[] bytes=json.writeValueAsBytes(body);e.sendResponseHeaders(status,status==204?-1:bytes.length);if(status!=204)e.getResponseBody().write(bytes);
   } catch(Throwable error) {e.sendResponseHeaders(500,-1);}finally {e.close();}
  });server.start();
  provisioner=new KeycloakProvisioner(new KeycloakEligibility(new KeycloakAdminSettings(true,issuer,"service","test-only",client,true)),new InvitationSettings(true,"justbaf-web","https://app.example.invalid/onboarding"));
 }
 @AfterEach void close() {server.stop(0);}
 @Test void scopedAccountMustKeepTheSameGroupAndSingleOwnershipMarkerOnRetry() {
  var scoped=scopedProvider();
  UUID operation=UUID.randomUUID(),tenant=UUID.randomUUID();
  String email="new+managed@example.invalid";
  var prepared=scoped.prepare(operation,tenant,"New user",email,false,null);
  var account=users.get(prepared.subject());
  assertThat(account.get("groups")).isEqualTo(List.of("/"+managedGroupName));
  assertThat(account.get("requiredActions")).isEqualTo(List.of("VERIFY_EMAIL","UPDATE_PASSWORD"));
  assertThat(scoped.directory(email)).hasSize(1);
  assertThat(prepared.groupId()).isNull();
  missingGroupMembership=true;
  assertThatThrownBy(()->scoped.prepare(operation,tenant,"New user",email,false,null)).isInstanceOf(IllegalArgumentException.class);
  missingGroupMembership=false;
  account.put("attributes",Map.of("justbafOperation",List.of(operation.toString(),"unexpected")));
  assertThatThrownBy(()->scoped.prepare(operation,tenant,"New user",email,false,null)).isInstanceOf(IllegalArgumentException.class);
  assertThat(users).hasSize(1);assertThat(emails+roleWrites+groupWrites).isZero();
 }
 @Test void invalidScopeOrEditableMarkerStopsBeforeCreatingAnyAccount() {
  var scoped=scopedProvider();
  ThrowableAssert.ThrowingCallable create=()->scoped.prepare(UUID.randomUUID(),UUID.randomUUID(),"New user","new@example.invalid",false,null);
  wrongGroup=true;
  assertThatThrownBy(create).isInstanceOf(IllegalArgumentException.class);
  wrongGroup=false;rolesOnGroup=true;
  assertThatThrownBy(create).isInstanceOf(IllegalArgumentException.class);
  rolesOnGroup=false;unsafeMarker=true;
  assertThatThrownBy(create).isInstanceOf(IllegalArgumentException.class);
  assertThat(users).isEmpty();assertThat(emails+roleWrites+groupWrites).isZero();
 }
 @Test void disabledEmailCannotBeReusedAndExistingUsersAreNeverMovedToTheManagedGroup() {
  var scoped=scopedProvider();String email="existing@example.invalid";
  var account=new LinkedHashMap<String,Object>(Map.of("id","existing","username","existing","email",email,"enabled",false));
  users.put("existing",account);
  assertThat(scoped.directory(email)).isEmpty();
  assertThatThrownBy(()->scoped.prepare(UUID.randomUUID(),UUID.randomUUID(),"User",email,false,null)).isInstanceOf(IllegalArgumentException.class);
  assertThat(users).hasSize(1);
  account.put("enabled",true);wrongGroup=true;
  assertThat(scoped.prepare(UUID.randomUUID(),UUID.randomUUID(),"User",email,false,"existing").subject()).isEqualTo("existing");
  assertThat(account).doesNotContainKeys("attributes","groups");assertThat(groupWrites).isZero();
 }
 @Test void provisionsOwnedIdentityTenantGroupAndRequiredActionsThenRequestsEmail() {
  UUID operation=UUID.randomUUID(),tenant=UUID.randomUUID();var result=provisioner.prepare(operation,tenant,"Admin","admin@example.invalid",true,null);
  assertThat(result.groupId()).isEqualTo("owned-group");assertThat(users).hasSize(1);assertThat(group.get("name")).isEqualTo("justbaf-tenant-"+tenant+"-admins");
  assertThat((List<?>)users.values().iterator().next().get("requiredActions")).extracting(Object::toString).contains("VERIFY_EMAIL","UPDATE_PASSWORD","CONFIGURE_TOTP");
  provisioner.sendInvitation(result,true);assertThat(emails).isOne();assertThat(roleWrites).isOne();assertThat(groupWrites).isOne();
  assertThat(provisioner.prepare(operation,tenant,"Admin","admin@example.invalid",true,null).subject()).isEqualTo(result.subject());assertThat(users).hasSize(1);
 }
 @Test void emailMatchRequiresExplicitSubjectAndCannotSilentlyMerge() {
  users.put("existing",new LinkedHashMap<>(Map.of("id","existing","username","existing-person","email","existing@example.invalid","enabled",true,"emailVerified",true,"requiredActions",List.of())));
  assertThatThrownBy(() -> provisioner.prepare(UUID.randomUUID(),UUID.randomUUID(),"Person","existing@example.invalid",false,null)).isInstanceOf(IllegalArgumentException.class);
  assertThat(provisioner.prepare(UUID.randomUUID(),UUID.randomUUID(),"Person","existing@example.invalid",false,"existing").subject()).isEqualTo("existing");
  assertThat(users).hasSize(1);assertThat(users.get("existing")).doesNotContainKey("attributes");
  assertThatThrownBy(() -> provisioner.prepare(UUID.randomUUID(),UUID.randomUUID(),"Person","different@example.invalid",false,"existing")).isInstanceOf(IllegalArgumentException.class);
 }
 @Test void foreignOperationMarkerOrTenantGroupIsNeverAdopted() {
  UUID operation=UUID.randomUUID();users.put("foreign",new LinkedHashMap<>(Map.of("id","foreign","username","justbaf-"+operation,"email","admin@example.invalid","enabled",true,"attributes",Map.of("justbafOperation",List.of("different")))));
  assertThatThrownBy(() -> provisioner.prepare(operation,UUID.randomUUID(),"Admin","admin@example.invalid",true,null)).isInstanceOf(IllegalArgumentException.class);assertThat(groupWrites).isZero();
 }
 @Test void groupOwnershipDriftStopsRoleAssignment() {
  group=new LinkedHashMap<>(Map.of("id","foreign-group","name","unrelated","attributes",Map.of("justbafTenant",List.of("someone-else"))));
  assertThatThrownBy(() -> provisioner.prepare(UUID.randomUUID(),UUID.randomUUID(),"Admin","admin@example.invalid",true,null)).isInstanceOf(IllegalArgumentException.class);assertThat(roleWrites).isZero();
 }
 @Test void emailRequestFailureIsReportedRatherThanClaimedDelivered() {
  var result=provisioner.prepare(UUID.randomUUID(),UUID.randomUUID(),"Person","person@example.invalid",false,null);failEmail=true;
  assertThatThrownBy(() -> provisioner.sendInvitation(result,false)).isInstanceOf(org.springframework.web.client.RestClientException.class);assertThat(emails).isOne();
 }
}
