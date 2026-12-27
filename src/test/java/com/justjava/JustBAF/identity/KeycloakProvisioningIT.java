package com.justjava.justbaf.identity;

import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import com.justjava.justbaf.identity.application.*;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import org.junit.jupiter.api.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.security.access.AccessDeniedException;
import org.testcontainers.Testcontainers;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import java.net.*;
import java.io.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

/** Actual isolated Keycloak + in-memory SMTP contract; no user realm/client is contacted. */
class KeycloakProvisioningIT {
 static GenericContainer<?> keycloak;static ServerSocket smtp;static ExecutorService mailThreads;static List<String> messages=new CopyOnWriteArrayList<>();
 static final String PASSWORD=UUID.randomUUID().toString(),SECRET=UUID.randomUUID().toString();static String issuer;static KeycloakProvisioner provider;
 private static final String ADMIN="/admin/realms/onboarding-test";
 private static final String SCOPED_CLIENT="group-provisioner",SCOPED_SECRET=UUID.randomUUID().toString();
 private static final List<String> SERVICE_SCOPES=List.of("basic","roles","profile","email","service_account","kc-admin-api");
 private static String base;
 private static RestClient testAdmin() {
  var form=new LinkedMultiValueMap<String,String>();form.add("grant_type","password");form.add("client_id","admin-cli");form.add("username","test-admin");form.add("password",PASSWORD);
  Map<?,?> token=RestClient.create(base).post().uri("/realms/master/protocol/openid-connect/token").contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(Map.class);
  return RestClient.builder().baseUrl(base).defaultHeaders(h -> h.setBearerAuth(String.valueOf(token.get("access_token")))).build();
 }
 @BeforeAll static void realm() throws Exception {
  smtp=new ServerSocket(0);mailThreads=Executors.newCachedThreadPool();
  mailThreads.submit(() -> {while(!smtp.isClosed())try {Socket socket=smtp.accept();mailThreads.submit(() -> deliver(socket));}catch(IOException closed){break;}});
  Testcontainers.exposeHostPorts(smtp.getLocalPort());
  keycloak=new GenericContainer<>("quay.io/keycloak/keycloak:26.8.3").withEnv("KC_BOOTSTRAP_ADMIN_USERNAME","test-admin").withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD",PASSWORD)
    .withEnv("KC_LOG_LEVEL","INFO,org.keycloak.services.managers.AuthenticationManager:DEBUG,org.keycloak.services.resources.admin:DEBUG")
   .withEnv("JAVA_OPTS_KC_HEAP","-Xms128m -Xmx512m").withCommand("start-dev").withExposedPorts(8080)
   .withCreateContainerCmdModifier(cmd -> cmd.getHostConfig().withPublishAllPorts(false)
     .withPortBindings(new PortBinding(Ports.Binding.bindIp("127.0.0.1"),ExposedPort.tcp(8080))))
   .waitingFor(Wait.forLogMessage(".*Keycloak .* started in .*Listening on:.*\\n",1)).withStartupTimeout(Duration.ofMinutes(3));
  keycloak.start();
  // Docker Desktop can present localhost as an external IP. Only this disposable,
  // loopback-bound server may use HTTP, including for its bootstrap token.
  var setup=keycloak.execInContainer("/bin/bash","-c",
    "exec /opt/keycloak/bin/kcadm.sh update realms/master -s sslRequired=NONE --no-config " +
    "--server http://127.0.0.1:8080 --realm master --user \"$KC_BOOTSTRAP_ADMIN_USERNAME\" --password \"$KC_BOOTSTRAP_ADMIN_PASSWORD\"");
  assertThat(setup.getExitCode()).as("Initialize loopback Keycloak test server").isZero();
  base="http://127.0.0.1:"+keycloak.getMappedPort(8080);issuer=base+"/realms/onboarding-test";
  var admin=testAdmin();
  admin.post().uri("/admin/realms").body(Map.of("realm","onboarding-test","enabled",true,"sslRequired","NONE","smtpServer",Map.of("host","host.testcontainers.internal","port",String.valueOf(smtp.getLocalPort()),"from","noreply@example.invalid","ssl","false","starttls","false","auth","false"))).retrieve().toBodilessEntity();
  Map<String,Object> profile=admin.get().uri("/admin/realms/onboarding-test/users/profile").retrieve().body(Map.class);
  var attributes=new ArrayList<Object>((List<?>)profile.get("attributes"));attributes.add(Map.of("name","justbafOperation","multivalued",true,"permissions",Map.of("view",List.of("admin"),"edit",List.of("admin"))));
  profile.put("attributes",attributes);admin.put().uri("/admin/realms/onboarding-test/users/profile").body(profile).retrieve().toBodilessEntity();
  admin.post().uri("/admin/realms/onboarding-test/clients").body(Map.of("clientId","justbaf-web","publicClient",true,"standardFlowEnabled",true,"redirectUris",List.of("https://app.example.invalid/onboarding"))).retrieve().toBodilessEntity();
  String app=client(admin,"justbaf-web");
  admin.post().uri("/admin/realms/onboarding-test/clients/"+app+"/roles").body(Map.of("name","justbaf-tenant-admin")).retrieve().toBodilessEntity();
  admin.post().uri("/admin/realms/onboarding-test/clients").body(Map.of("clientId","tenant-provisioner","serviceAccountsEnabled",true,"publicClient",false,"secret",SECRET,"fullScopeAllowed",true,"defaultClientScopes",SERVICE_SCOPES)).retrieve().toBodilessEntity();
  String service=client(admin,"tenant-provisioner"),management=client(admin,"realm-management");
  Map<?,?> serviceUser=admin.get().uri("/admin/realms/onboarding-test/clients/"+service+"/service-account-user").retrieve().body(Map.class);
  List<?> roles=admin.get().uri("/admin/realms/onboarding-test/clients/"+management+"/roles").retrieve().body(List.class);
  var selected=roles.stream().filter(r -> r instanceof Map<?,?> m && Set.of("manage-users","query-users","query-groups","view-clients").contains(m.get("name"))).toList();
  admin.post().uri("/admin/realms/onboarding-test/users/"+serviceUser.get("id")+"/role-mappings/clients/"+management).body(selected).retrieve().toBodilessEntity();
  var serviceForm=new LinkedMultiValueMap<String,String>();serviceForm.add("grant_type","client_credentials");serviceForm.add("client_id","tenant-provisioner");serviceForm.add("client_secret",SECRET);
  Map<?,?> serviceToken=RestClient.create(issuer).post().uri("/protocol/openid-connect/token").contentType(MediaType.APPLICATION_FORM_URLENCODED).body(serviceForm).retrieve().body(Map.class);
  String encoded=String.valueOf(serviceToken.get("access_token")).split("[.]")[1];
  Map<?,?> claims=tools.jackson.databind.json.JsonMapper.builder().build().readValue(Base64.getUrlDecoder().decode(encoded),Map.class);
  assertThat(String.valueOf(claims.get("iss"))).isEqualTo(issuer);
  assertThat(String.valueOf(claims.get("resource_access"))).contains("manage-users");
  try {RestClient.create(base).get().uri("/admin/realms/onboarding-test/users?max=1").headers(h -> h.setBearerAuth(String.valueOf(serviceToken.get("access_token")))).retrieve().toBodilessEntity();}
  catch(RuntimeException failure) {
   String logs=keycloak.getLogs().lines().filter(l -> l.contains("WARN")||l.contains("ERROR")||l.contains("Failed")||l.contains("Invalid")||l.contains("invalid"))
    .reduce("",(a,b)->a+"\n"+b).replace(SECRET,"[redacted]").replace(SCOPED_SECRET,"[redacted]").replace(PASSWORD,"[redacted]").replaceAll("eyJ[A-Za-z0-9_.-]+","[redacted]");
   throw new AssertionError("Service-token admin verification failed; aud="+claims.get("aud")+"; "+logs,failure);
  }
  var transport=new KeycloakEligibility(new KeycloakAdminSettings(true,issuer,"tenant-provisioner",SECRET,app,true));
  provider=new KeycloakProvisioner(transport,new InvitationSettings(true,"justbaf-web","https://app.example.invalid/onboarding"));
 }
 static String client(RestClient admin,String name) {
  List<?> clients=admin.get().uri(b -> b.path("/admin/realms/onboarding-test/clients").queryParam("clientId",name).build()).retrieve().body(List.class);
  return String.valueOf(((Map<?,?>)clients.getFirst()).get("id"));
 }
 static void deliver(Socket socket) {
  try(socket;var in=new BufferedReader(new InputStreamReader(socket.getInputStream()));var out=new PrintWriter(socket.getOutputStream(),true)) {
   socket.setSoTimeout(20000);out.print("220 local SMTP\r\n");out.flush();String line;
   while((line=in.readLine())!=null) {
    if(line.startsWith("DATA")) {out.print("354 End with dot\r\n");out.flush();var body=new StringBuilder();while((line=in.readLine())!=null&&!line.equals("."))body.append(line).append('\n');messages.add(body.toString());out.print("250 queued\r\n");}
    else if(line.startsWith("QUIT")){out.print("221 bye\r\n");out.flush();break;}
    else out.print("250 OK\r\n");out.flush();
   }
  } catch(IOException ignored) {}
 }
 @AfterAll static void close() throws Exception {if(keycloak!=null)keycloak.stop();if(smtp!=null)smtp.close();if(mailThreads!=null)mailThreads.shutdownNow();}
 @Test void actualKeycloakCreatesReconcilesInvitesAndIsolatesTenantGroups() throws Exception {
  UUID operation=UUID.randomUUID(),tenant=UUID.randomUUID();com.justjava.justbaf.identity.api.IdentityProvisioner.Prepared first;
  try {first=provider.prepare(operation,tenant,"Initial Admin","real-admin@example.invalid",true,null);}
  catch(RuntimeException failure) {
   String logs=keycloak.getLogs().lines().filter(l -> l.contains("WARN")||l.contains("ERROR")).reduce("",(a,b)->a+"\n"+b).replace(SECRET,"[redacted]").replace(SCOPED_SECRET,"[redacted]").replace(PASSWORD,"[redacted]").replaceAll("eyJ[A-Za-z0-9_.-]+","[redacted]");
   throw new AssertionError("Isolated Keycloak provisioning failure; server warnings:"+logs,failure);
  }
  assertThat(provider.prepare(operation,tenant,"Initial Admin","real-admin@example.invalid",true,null).subject()).isEqualTo(first.subject());
  provider.requireTenantAdministrator(new ActorIdentity(issuer,first.subject()),first.groupId());
  provider.sendInvitation(first,true);
  assertSingleMessage("real-admin@example.invalid");
  assertThat(provider.account(new ActorIdentity(issuer,first.subject())).emailVerified()).isFalse();
  var second=provider.prepare(UUID.randomUUID(),UUID.randomUUID(),"Initial Admin","real-admin@example.invalid",true,first.subject());
  provider.removeGroup(first.subject(),first.groupId());provider.requireTenantAdministrator(new ActorIdentity(issuer,first.subject()),second.groupId());
  assertThatThrownBy(() -> provider.requireTenantAdministrator(new ActorIdentity(issuer,first.subject()),first.groupId())).isInstanceOf(AccessDeniedException.class);
  assertThat(provider.directory("real-admin@example.invalid")).hasSize(1);
 }

 private static void assertSingleMessage(String recipient) throws InterruptedException {
  long deadline=System.nanoTime()+Duration.ofSeconds(10).toNanos();
  while(messages.stream().noneMatch(m -> m.contains(recipient)) && System.nanoTime()<deadline) Thread.sleep(50);
  assertThat(messages.stream().filter(m -> m.contains(recipient)).count()).isOne();
 }

 private static String createResource(RestClient admin,String path,Map<String,?> body) {
  URI location=admin.post().uri(ADMIN+path).body(body).retrieve().toBodilessEntity().getHeaders().getLocation();
  assertThat(location).isNotNull();
  return location.getPath().substring(location.getPath().lastIndexOf('/')+1);
 }

 private static RestClient scopedWriter(RestClient admin,String groupId) {
  admin.put().uri(ADMIN).body(Map.of("adminPermissionsEnabled",true)).retrieve().toBodilessEntity();
  String service=createResource(admin,"/clients",Map.of("clientId",SCOPED_CLIENT,"serviceAccountsEnabled",true,
    "publicClient",false,"secret",SCOPED_SECRET,"standardFlowEnabled",false,"directAccessGrantsEnabled",false,
    "fullScopeAllowed",false,"defaultClientScopes",SERVICE_SCOPES));
  String management=client(admin,"realm-management");
  Map<?,?> account=admin.get().uri(ADMIN+"/clients/"+service+"/service-account-user").retrieve().body(Map.class);
  List<?> roles=admin.get().uri(ADMIN+"/clients/"+management+"/roles").retrieve().body(List.class);
  var queries=roles.stream().filter(r -> r instanceof Map<?,?> m && Set.of("query-users","query-groups").contains(m.get("name"))).toList();
  assertThat(queries).hasSize(2);
  admin.post().uri(ADMIN+"/users/"+account.get("id")+"/role-mappings/clients/"+management).body(queries).retrieve().toBodilessEntity();
  admin.post().uri(ADMIN+"/clients/"+service+"/scope-mappings/clients/"+management).body(queries).retrieve().toBodilessEntity();
  String permissions=ADMIN+"/clients/"+client(admin,"admin-permissions")+"/authz/resource-server";
  String policy="managed-user-provisioner";
  admin.post().uri(permissions+"/policy/user").body(Map.of("name",policy,"logic","POSITIVE",
    "users",List.of(account.get("id")))).retrieve().toBodilessEntity();
  admin.post().uri(permissions+"/permission/scope").body(Map.of("name","provision-only-managed-users",
    "resourceType","Groups","resources",List.of(groupId),"policies",List.of(policy),
    "scopes",List.of("view","view-members","manage-members","manage-membership"))).retrieve().toBodilessEntity();

  var form=new LinkedMultiValueMap<String,String>();
  form.add("grant_type","client_credentials");form.add("client_id",SCOPED_CLIENT);form.add("client_secret",SCOPED_SECRET);
  Map<?,?> token=RestClient.create(issuer).post().uri("/protocol/openid-connect/token")
    .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(Map.class);
  return RestClient.builder().baseUrl(base+ADMIN).defaultHeaders(h -> h.setBearerAuth(String.valueOf(token.get("access_token")))).build();
 }

 @Test void ordinaryUserCreationAndInvitationAreConfinedToTheManagedGroup() throws Exception {
  RestClient admin=testAdmin();
  String groupId=createResource(admin,"/groups",Map.of("name","justbaf-managed-users"));
  String unrelated=createResource(admin,"/users",Map.of("username","unrelated","email","unrelated@example.invalid",
    "firstName","Other","lastName","User","enabled",true));
  RestClient writer=scopedWriter(admin,groupId);
  assertThatThrownBy(() -> writer.get().uri("/users/"+unrelated).retrieve().toBodilessEntity())
    .isInstanceOf(HttpClientErrorException.Forbidden.class);
  assertThatThrownBy(() -> writer.post().uri("/users").body(Map.of("username","outside-group","enabled",true))
    .retrieve().toBodilessEntity()).isInstanceOf(HttpClientErrorException.Forbidden.class);

  String app=client(admin,"justbaf-web");
  var reader=new KeycloakEligibility(new KeycloakAdminSettings(true,issuer,"tenant-provisioner",SECRET,app,true));
  var scoped=new KeycloakProvisioner(reader,new InvitationSettings(true,"justbaf-web","https://app.example.invalid/onboarding"),
    new ProvisioningClientSettings(true,issuer,SCOPED_CLIENT,SCOPED_SECRET,app,true,UUID.fromString(groupId)));
  UUID operation=UUID.randomUUID(),tenant=UUID.randomUUID();
  String email="ordinary@example.invalid";
  var first=scoped.prepare(operation,tenant,"Ordinary User",email,false,null);
  var retried=scoped.prepare(operation,tenant,"Ordinary User",email,false,null);
  assertThat(retried.subject()).isEqualTo(first.subject());
  assertThat(first.groupId()).isNull();
  assertThat(scoped.directory(email)).singleElement().satisfies(candidate -> assertThat(candidate.subject()).isEqualTo(first.subject()));
  List<?> memberships=admin.get().uri(ADMIN+"/users/"+first.subject()+"/groups").retrieve().body(List.class);
  assertThat(memberships).hasSize(1);
  assertThat(((Map<?,?>)memberships.getFirst()).get("id")).isEqualTo(groupId);
  Map<?,?> created=admin.get().uri(ADMIN+"/users/"+first.subject()).retrieve().body(Map.class);
  assertThat(((Map<?,?>)created.get("attributes")).get("justbafOperation")).isEqualTo(List.of(operation.toString()));
  assertThat(created.get("emailVerified")).isEqualTo(false);
  assertThat((List<?>)created.get("requiredActions")).extracting(Object::toString)
    .containsExactlyInAnyOrder("VERIFY_EMAIL","UPDATE_PASSWORD");
  scoped.sendInvitation(retried,false);
  assertSingleMessage(email);
 }
}
