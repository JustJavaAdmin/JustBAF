package com.justjava.justbaf.web;
import com.justjava.justbaf.OfflineIdentityConfiguration;
import com.justjava.justbaf.config.SecurityConfig;
import com.justjava.justbaf.administration.api.TenantOnboarding;
import com.justjava.justbaf.identity.api.IdentityProvisioner;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.Instant;
import java.util.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
@WebMvcTest(TenantOnboardingController.class)
@Import({SecurityConfig.class,OfflineIdentityConfiguration.class})
class TenantOnboardingWebTest {
 @Autowired MockMvc mvc;@MockitoBean TenantOnboarding onboarding;
 @MockitoBean com.justjava.justbaf.security.api.SecurityDenials denials;
 @MockitoBean com.justjava.justbaf.tenant.api.WorkspaceAccess workspaces;
 @MockitoBean com.justjava.justbaf.security.api.ConfigurationAccess permissions;
 final UUID tenant=UUID.randomUUID(),resource=UUID.randomUUID();
 private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor operator() {
  return oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid").claim("acr","mfa").claim("auth_time",Instant.now())).authorities(() -> "ROLE_JUSTBAF_PLATFORM_ADMIN");
 }
 Map<String,Object> snapshot() {
  var state=new LinkedHashMap<String,Object>();state.put("tenant",Map.of("id",tenant,"name","<script>Tenant</script>","status","ACTIVE","revision",3));state.put("quotas",Map.of("organizations",10,"memberships",100,"administrators",5));
  state.put("organizations",List.of(Map.of("id",resource,"name","Main","status","ACTIVE")));state.put("memberships",List.of(Map.of("id",resource,"display_name","Member","status","ACTIVE")));
  state.put("administrators",List.of(Map.of("id",resource,"subject","administrator","display_name","Administrator","status","ACTIVE")));
  state.put("invitations",List.of(authorInvitation(resource)));
  state.put("operations",List.of(Map.of("id",resource,"kind","PROVISION","state","RECONCILIATION_REQUIRED","stage","EMAIL_SENDING","attempts",1,"last_code","EMAIL_OUTCOME_UNCERTAIN")));
  state.put("approvals",List.of(Map.of("id",resource,"payload",Map.of("bundle","AUTHOR"))));state.put("access",List.of(Map.of("id",resource,"bundle","REQUESTER","membership_id",resource,"display_name","Member")));
  state.put("attempts",List.of());state.put("setup",null);state.put("profile",Map.of("time_zone","UTC","currency","NGN"));state.put("audit",List.of(Map.of("action","INVITE","reason","<script>Reason</script>","issuer","https://identity.example.invalid","subject","operator","occurred_at",Instant.now().toString(),"command_key",resource)));return state;
 }
 private Map<String,Object> authorInvitation(UUID id) {
  return Map.of("id",id,"name","Invitee","email","invite@example.invalid","state","APPROVAL_REQUIRED","bundle","AUTHOR",
    "maker_issuer","https://identity.example.invalid","maker_subject","inviter","expires_at",Instant.now().plusSeconds(3600).toString());
 }
 @ParameterizedTest
 @CsvSource({
   "https://identity.example.invalid, inviter, ROLE_JUSTBAF_TENANT_ADMIN, false",
   "https://identity.example.invalid, inviter, ROLE_JUSTBAF_PLATFORM_ADMIN, false",
   "https://identity.example.invalid, reviewer, ROLE_JUSTBAF_PLATFORM_ADMIN, true",
   "https://other.example.invalid, inviter, ROLE_JUSTBAF_TENANT_ADMIN, true"
 })
 void invitationApprovalRequiresAnIndependentIdentityOnConsoleAndSearch(String issuer,String subject,String role,boolean canApprove) throws Exception {
  var viewer=oidcLogin().idToken(t -> t.issuer(issuer).subject(subject)).authorities(() -> role);
  var path="/administration/tenants/"+tenant;
  when(onboarding.snapshot(any(),eq(tenant))).thenReturn(snapshot());
  // Search results can contain invitations outside the console preview.
  when(onboarding.records(any(),eq(tenant),eq("invitations"),eq(""),isNull(),eq(25)))
    .thenReturn(Map.of("records",List.of(authorInvitation(UUID.randomUUID()))));
  for(var request:List.of(get(path+"/manage"),get(path+"/records").param("collection","invitations"))) {
   var page=mvc.perform(request.with(viewer)).andExpect(status().isOk())
     .andExpect(content().string(containsString("value=\"REVOKE_INVITE\"")));
   var approve=containsString("value=\"APPROVE_INVITE\"");
   var label=containsString("Approve invitation independently");
   var waiting=containsString("Awaiting approval from another administrator.");
   page.andExpect(content().string(canApprove?approve:not(approve)))
     .andExpect(content().string(canApprove?label:not(label)))
     .andExpect(content().string(canApprove?not(waiting):waiting));
  }
 }
 @Test void consoleRendersAllSixFeatureControlsWithEscapedEvidence() throws Exception {
  when(onboarding.snapshot(any(),eq(tenant))).thenReturn(snapshot());
  mvc.perform(get("/administration/tenants/"+tenant+"/manage").with(operator())).andExpect(status().isOk())
   .andExpect(content().string(containsString("&lt;script&gt;Tenant&lt;/script&gt;"))).andExpect(content().string(containsString("&lt;script&gt;Reason&lt;/script&gt;")))
   .andExpect(content().string(containsString("Save capacity"))).andExpect(content().string(containsString("Invite employee")))
   .andExpect(content().string(containsString("Check email"))).andExpect(content().string(not(containsString("name=\"selectedSubject\""))))
   .andExpect(content().string(containsString("Active memberships"))).andExpect(content().string(containsString("Needs attention")))
   .andExpect(content().string(containsString("Reconcile and retry operation"))).andExpect(content().string(containsString("last active administrator")));
 }
 private Map<String,Object> provisioning() {
  var state=snapshot();
  state.put("tenant",Map.of("id",tenant,"name","Tenant","status","PROVISIONING","revision",3));
  state.put("setup",Map.of("administrator_name","Example Admin","administrator_email","admin@example.invalid"));
  state.put("invitations",List.of());
  return state;
 }
 @Test void initialAccountSearchRequiresAChoiceAndPostsTheExplicitSubject() throws Exception {
  String contact="admin@example.invalid";
  when(onboarding.snapshot(any(),eq(tenant))).thenReturn(provisioning());
  when(onboarding.directory(any(),eq(tenant),eq(contact))).thenReturn(List.of(new IdentityProvisioner.Candidate("existing-id","existing-user",contact)));
  mvc.perform(get("/administration/tenants/"+tenant+"/manage").with(operator()).param("email",contact))
   .andExpect(status().isOk()).andExpect(content().string(containsString("Example Admin - "+contact)))
   .andExpect(content().string(containsString("<select name=\"selectedSubject\" required>")))
   .andExpect(content().string(containsString("<option value=\"\" selected disabled>Choose the matching account</option>")))
   .andExpect(content().string(containsString("value=\"existing-id\">existing-user - "+contact)))
   .andExpect(content().string(not(containsString("JustBAF will create an account"))))
   .andExpect(content().string(containsString("Review setup progress")))
   .andExpect(content().string(not(containsString("name=\"action\" value=\"ACTIVATE\""))));
  mvc.perform(post("/administration/tenants/"+tenant+"/commands").with(operator()).with(csrf())
   .param("commandKey",UUID.randomUUID().toString()).param("expectedRevision","3").param("action","INITIAL_INVITE")
   .param("selectedSubject","existing-id").param("reason","Reviewed administrator"))
   .andExpect(redirectedUrl("/administration/tenants/"+tenant+"/manage#invite"))
   .andExpect(flash().attribute("tenantFeedback",containsString("Invitation recorded")));
  verify(onboarding).command(any(),eq(tenant),argThat(c -> "INITIAL_INVITE".equals(c.action())&&"existing-id".equals(c.payload().get("selectedSubject"))));
 }
 @Test void newAdministratorCanBeCreatedAndUnrelatedSearchCannotReplaceReviewedContact() throws Exception {
  when(onboarding.snapshot(any(),eq(tenant))).thenReturn(provisioning());
  String path="/administration/tenants/"+tenant+"/manage";
  mvc.perform(get(path).with(operator())).andExpect(status().isOk())
   .andExpect(content().string(containsString("Check email")))
   .andExpect(content().string(containsString("value=\"admin@example.invalid\"")))
   .andExpect(content().string(not(containsString("Start initial administrator onboarding"))))
   .andExpect(content().string(not(containsString("name=\"selectedSubject\""))));
  when(onboarding.directory(any(),eq(tenant),eq("admin@example.invalid"))).thenReturn(List.of());
  mvc.perform(get(path).with(operator()).param("email","admin@example.invalid")).andExpect(status().isOk())
   .andExpect(content().string(containsString("No enabled account was found")))
   .andExpect(content().string(containsString("Start initial administrator onboarding")))
   .andExpect(content().string(containsString("JustBAF will create an account and email a setup link")));
  mvc.perform(get(path).with(operator()).param("email","elsewhere@example.invalid")).andExpect(status().isOk())
   .andExpect(content().string(containsString("That search used a different email")))
   .andExpect(content().string(not(containsString("Start initial administrator onboarding"))));
 }
 @Test void regularInvitationRequiresExplicitSelectionAndExplainsOnlyTheCurrentStatus() throws Exception {
  String contact="invite@example.invalid";
  var state=snapshot();
  when(onboarding.snapshot(any(),eq(tenant))).thenReturn(state);
  when(onboarding.directory(any(),eq(tenant),eq(contact))).thenReturn(List.of(new IdentityProvisioner.Candidate("first","user-one",contact),new IdentityProvisioner.Candidate("second","user-two",contact)));
  String path="/administration/tenants/"+tenant+"/manage";
  for(String status:List.of("PENDING","READY")) {
   state.put("invitations",List.of(Map.of("id",resource,"name","Invitee","email",contact,"state",status,"bundle","REQUESTER","expires_at",Instant.now().plusSeconds(3600).toString())));
   var page=mvc.perform(get(path).with(operator()).param("email",contact)).andExpect(status().isOk())
    .andExpect(content().string(containsString("Send invitation")))
    .andExpect(content().string(containsString("<select name=\"selectedSubject\" required>")))
    .andExpect(content().string(containsString("user-one - "+contact))).andExpect(content().string(containsString("user-two - "+contact)))
    .andExpect(content().string(not(containsString("JustBAF will create an account"))));
   if(status.equals("PENDING"))page.andExpect(content().string(containsString("for progress or errors"))).andExpect(content().string(not(containsString("Delivery is unconfirmed"))));
   else page.andExpect(content().string(containsString("Delivery is unconfirmed"))).andExpect(content().string(not(containsString("for progress or errors"))));
  }
 }
 @Test void firstAdministratorSetupGatesTheWizardAndTracksTheExistingInvitation() throws Exception {
  var state=provisioning();
  var path="/administration/tenants/"+tenant+"/manage";
  state.put("quotas",Map.of("organizations",10,"memberships",100,"administrators",5,"configured",false));
  when(onboarding.snapshot(any(),eq(tenant))).thenReturn(state);
  mvc.perform(get(path).with(operator())).andExpect(status().isOk())
    .andExpect(content().string(containsString("Save the capacity limits")))
    .andExpect(content().string(not(containsString("id=\"directory-email\""))));
  state.put("quotas",Map.of("organizations",10,"memberships",100,"administrators",5,"configured",true));
  state.put("invitations",List.of(Map.of("id",resource,"name","Admin","email","admin@example.invalid",
      "initial",true,"state","PENDING","bundle","REQUESTER","expires_at",Instant.now().plusSeconds(3600).toString())));
  mvc.perform(get(path).with(operator())).andExpect(status().isOk())
    .andExpect(content().string(containsString("Track the administrator invitation")))
    .andExpect(content().string(not(containsString("id=\"directory-email\""))))
    .andExpect(content().string(containsString("name=\"action\" value=\"RESEND_INVITE\"")))
    .andExpect(content().string(containsString("name=\"invitationId\" value=\""+resource+"\"")));
  state.put("invitations",List.of(Map.of("id",resource,"name","Admin","email","admin@example.invalid",
      "initial",true,"state","ACCEPTED","bundle","REQUESTER","expires_at",Instant.now().minusSeconds(600).toString())));
  mvc.perform(get(path).with(operator())).andExpect(status().isOk())
    .andExpect(content().string(containsString("Activate verified tenant")))
    .andExpect(content().string(containsString("name=\"action\" value=\"ACTIVATE\"")));
 }
 @Test void expiredInvitationsCanBeRevokedButNotApprovedOrResent() throws Exception {
  var state=provisioning();
  var path="/administration/tenants/"+tenant;
  var expired=List.of(Map.of("id",resource,"name","Admin","email","admin@example.invalid",
    "initial",true,"state","READY","bundle","REQUESTER","expires_at","2020-01-01T12:00:00.001+01:00"),
    Map.of("id",UUID.randomUUID(),"name","Employee","email","another@example.invalid",
    "state","APPROVAL_REQUIRED","bundle","AUTHOR","expires_at","2020-01-01T00:00:00Z",
    "maker_issuer","https://identity.example.invalid","maker_subject","inviter"));
  state.put("invitations",expired);
  when(onboarding.snapshot(any(),eq(tenant))).thenReturn(state);
  when(onboarding.records(any(),eq(tenant),eq("invitations"),eq(""),isNull(),eq(25))).thenReturn(Map.of("records",expired));
  for(var request:List.of(get(path+"/manage"),get(path+"/records").param("collection","invitations"))) {
   mvc.perform(request.with(operator())).andExpect(status().isOk())
     .andExpect(content().string(containsString("Expired")))
     .andExpect(content().string(containsString("value=\"REVOKE_INVITE\"")))
     .andExpect(content().string(not(containsString("Awaiting approval from another administrator."))))
     .andExpect(content().string(not(containsString("value=\"RESEND_INVITE\""))))
     .andExpect(content().string(not(containsString("value=\"APPROVE_INVITE\""))));
  }
 }
 @Test void suspendedTenantShowsOnlyPermittedChanges() throws Exception {
  var state=snapshot();
  state.put("tenant",Map.of("id",tenant,"name","Tenant","status","SUSPENDED","revision",4));
  when(onboarding.snapshot(any(),eq(tenant))).thenReturn(state);
  var page=mvc.perform(get("/administration/tenants/"+tenant+"/manage").with(operator())).andExpect(status().isOk());
  for(String action:List.of("QUOTAS","OFFBOARD","ORGANIZATION_STATUS","REQUEST_ACCESS","REVOKE_ACCESS","APPROVE_ACCESS","REJECT_ACCESS","APPROVE_INVITE"))
   page.andExpect(content().string(not(containsString("value=\""+action+"\""))));
  for(String action:List.of("TENANT_STATUS","REVOKE_MEMBERSHIP","REVOKE_INVITE","RETRY_OPERATION"))
   page.andExpect(content().string(containsString("value=\""+action+"\"")));
 }
 @Test void administratorRecordSearchRespectsTheFullAssignmentSnapshot() throws Exception {
  var state=snapshot();
  var path="/administration/tenants/"+tenant+"/records";
  var admin=Map.of("id",resource,"display_name","Current administrator","status","ACTIVE");
  when(onboarding.snapshot(any(),eq(tenant))).thenReturn(state);
  when(onboarding.records(any(),eq(tenant),eq("administrators"),eq(""),isNull(),eq(25))).thenReturn(Map.of("records",List.of(admin)));
  state.put("administrators",List.of(admin,Map.of("id",UUID.randomUUID(),"status","ACTIVE","valid_to","2020-01-01T00:00:00Z")));
  mvc.perform(get(path).param("collection","administrators").with(operator())).andExpect(status().isOk())
   .andExpect(content().string(containsString("last active administrator")))
   .andExpect(content().string(not(containsString("value=\"REVOKE_ADMINISTRATOR\""))));
  state.put("administrators",List.of(admin,Map.of("id",UUID.randomUUID(),"status","ACTIVE")));
  mvc.perform(get(path).param("collection","administrators").with(operator())).andExpect(status().isOk())
   .andExpect(content().string(containsString("value=\"REVOKE_ADMINISTRATOR\"")));
 }
 @Test void tenantAdministratorChecksOneAddressBeforeEnteringDetailsAndSeesOnlyActiveOrganizations() throws Exception {
  var state=snapshot();
  state.put("organizations",List.of(Map.of("id",resource,"name","Head Office","status","ACTIVE"),Map.of("id",UUID.randomUUID(),"name","Former branch","status","INACTIVE")));
  when(onboarding.snapshot(any(),eq(tenant))).thenReturn(state);
  var admin=oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid")).authorities(() -> "ROLE_JUSTBAF_TENANT_ADMIN");
  String path="/administration/tenants/"+tenant+"/manage";
  mvc.perform(get(path).with(admin)).andExpect(status().isOk())
   .andExpect(content().string(containsString("id=\"directory-email\"")))
   .andExpect(content().string(not(containsString("id=\"invite-bundle\""))))
   .andExpect(content().string(not(containsString("Save capacity"))));
  mvc.perform(get(path).with(admin).param("email"," new@example.invalid ")).andExpect(status().isOk())
   .andExpect(content().string(containsString("data-start=\"new-invitation\"")))
   .andExpect(content().string(containsString("name=\"email\" value=\"new@example.invalid\"")))
   .andExpect(content().string(not(containsString("id=\"directory-email\""))))
   .andExpect(content().string(containsString(">Head Office</option>")))
   .andExpect(content().string(not(containsString(">Former branch</option>"))))
   .andExpect(content().string(containsString("name=\"selectedSubject\" value=\"\"")));
  verify(onboarding).directory(any(),eq(tenant),eq("new@example.invalid"));
  verify(onboarding,never()).command(any(),any(),any());
 }
 @Test void csrfAndAuthenticationProtectWrites() throws Exception {
  mvc.perform(get("/administration/tenants/"+tenant+"/manage")).andExpect(status().is3xxRedirection());
  mvc.perform(post("/onboarding/accept").with(operator()).param("invitationId",resource.toString()).param("commandKey",UUID.randomUUID().toString())).andExpect(status().isForbidden());verifyNoInteractions(onboarding);
 }
 @Test void commandActorComesFromPrincipalAndReplayRetainsServerPayload() throws Exception {
  UUID key=UUID.randomUUID();var session=new MockHttpSession();when(onboarding.command(any(),eq(tenant),any())).thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Uncertain result"));
  mvc.perform(post("/administration/tenants/"+tenant+"/commands").with(operator()).with(csrf()).session(session).param("commandKey",key.toString()).param("expectedRevision","3").param("action","QUOTAS").param("organizations","10").param("memberships","100").param("administrators","5").param("reason","Approved change"))
   .andExpect(status().isServiceUnavailable()).andExpect(content().string(containsString(key.toString())));
  when(onboarding.command(any(),eq(tenant),any())).thenReturn(Map.of("tenantId",tenant));
  mvc.perform(post("/administration/tenants/"+tenant+"/retry").with(operator()).with(csrf()).session(session).param("commandKey",key.toString()))
   .andExpect(redirectedUrl("/administration/tenants/"+tenant+"/manage#capacity"))
   .andExpect(flash().attribute("tenantFeedback","Changes saved."));
  verify(onboarding,times(2)).command(argThat(a -> a.platform()&&a.identity().issuer().equals("https://identity.example.invalid")),eq(tenant),argThat(c -> c.commandKey().equals(key)&&c.action().equals("QUOTAS")&&"100".equals(c.payload().get("memberships"))));
 }
 @Test void ownInvitationsRenderAcceptanceAndAcceptedGuidance() throws Exception {
  when(onboarding.enabled()).thenReturn(true);when(onboarding.invitations(any())).thenReturn(List.of(Map.of("id",resource,"tenant","Tenant","organization","Main","administrator",true,"state","READY")));
  mvc.perform(get("/onboarding").with(operator())).andExpect(status().isOk()).andExpect(content().string(containsString("Accept verified invitation")));
 }
 @Test void recordSearchRendersActionsAndPreservesCursorFilters() throws Exception {
  when(onboarding.snapshot(any(),eq(tenant))).thenReturn(snapshot());when(onboarding.records(any(),eq(tenant),eq("memberships"),eq("Member"),isNull(),eq(25)))
   .thenReturn(Map.of("records",List.of(Map.of("id",resource,"display_name","Member","status","ACTIVE")),"nextBefore",resource.toString()));
  mvc.perform(get("/administration/tenants/"+tenant+"/records").with(operator()).param("collection","memberships").param("query","Member"))
   .andExpect(status().isOk()).andExpect(content().string(containsString("Revoke membership"))).andExpect(content().string(containsString("query=Member"))).andExpect(content().string(containsString("Next page")));
 }
 @Test void freshAuthenticationRejectsExternalReturnUrls() throws Exception {
  mvc.perform(get("/administration/reauthenticate").with(operator()).param("returnTo","https://foreign.invalid")).andExpect(status().isUnprocessableEntity());
  mvc.perform(get("/administration/reauthenticate").with(operator()).param("returnTo","/onboarding")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/oauth2/authorization/keycloak?fresh=true"));
 }
 @Test void strictApiRejectsActorInjectionAndTrailingJson() throws Exception {
  String json="{\"commandKey\":\""+resource+"\",\"expectedRevision\":3,\"action\":\"ACTIVATE\",\"payload\":{\"reason\":\"Approved\"}}";
  for(String body:List.of(json+" {}",json.substring(0,json.length()-1)+",\"platform\":true}"))
   mvc.perform(post("/api/v1/administration/tenants/"+tenant+"/commands").with(operator()).with(csrf()).contentType("application/json").content(body)).andExpect(status().isUnprocessableEntity());
  verifyNoInteractions(onboarding);
 }
}
