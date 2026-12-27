package com.justjava.justbaf.web;

import com.justjava.justbaf.administration.api.TenantOnboarding;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import jakarta.servlet.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.http.*;
import tools.jackson.databind.json.JsonMapper;
import java.time.Instant;
import java.util.*;

@Controller
public class TenantOnboardingController {
 private static final JsonMapper JSON=JsonMapper.builder().enable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).enable(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
 private final TenantOnboarding onboarding;
 public TenantOnboardingController(TenantOnboarding onboarding) {this.onboarding=onboarding;}
 private TenantOnboarding.Actor actor(OidcUser user,Authentication authentication) {
  return new TenantOnboarding.Actor(WorkspaceSession.identity(user),authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_JUSTBAF_PLATFORM_ADMIN")),
   authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_JUSTBAF_TENANT_ADMIN")),user.getIdToken().getClaimAsString("acr"),user.getIdToken().getClaimAsInstant("auth_time"));
 }
 @GetMapping("/administration/tenants/{id}/manage")
 public String console(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,Authentication authentication,Model model,@RequestParam(defaultValue="") String email) {
  var actor=actor(user,authentication);
  var state=onboarding.snapshot(actor,id);
  var actions=actions(state,rows(state,"invitations"),actor.identity());
  model.addAttribute("state",state);
  model.addAttribute("actions",actions);
  model.addAttribute("overview",overview(state,actions));
  model.addAttribute("platform",actor.platform());
  email=email.strip();
  model.addAttribute("email",email);
  model.addAttribute("candidates",email.isBlank()?List.of():onboarding.directory(actor,id,email));model.addAttribute("keys",new FormKeys());
  model.addAttribute("bundles",List.of("REQUESTER","READER","AUTHOR","TESTER","RELEASE_APPROVER","PUBLISHER","AUTHORITY_MANAGER","AUDITOR"));return "administration/onboarding-console";
 }
 // The snapshot deliberately caps most collections. Never present a truncated count as a total.
 private static List<Map<?,?>> rows(Map<String,Object> state,String key) {
  List<Map<?,?>> rows=new ArrayList<>();
  if(state.get(key) instanceof List<?> list) for(Object item:list) if(item instanceof Map<?,?> row) rows.add(row);
  return rows;
 }
 private static String activeCount(List<Map<?,?>> rows) {
  long active=rows.stream().filter(row -> "ACTIVE".equals(row.get("status"))).count();
  return active+(rows.size()>=201?"+":"");
 }
 private static Map<String,String> names(List<Map<?,?>> rows,String field) {
  Map<String,String> result=new HashMap<>();
  for(var row:rows) if(row.get("id")!=null && row.get(field)!=null)
   result.put(row.get("id").toString(),row.get(field).toString());
  return result;
 }
 // Presentation hints only. Commands always re-check the current database and IAM state.
 public record ActionHints(boolean editable,boolean canRemoveAdministrator,Set<Object> expiredInvites,Set<Object> approvableInvites) {}
 private static Instant instant(Object value) {
  return value==null ? null : Instant.parse(value.toString());
 }
 private static ActionHints actions(Map<String,Object> state,List<Map<?,?>> invitations,ActorIdentity viewer) {
  var now=Instant.now();
  var admins=rows(state,"administrators");
  long current=admins.stream().filter(a -> "ACTIVE".equals(a.get("status")))
    .filter(a -> a.get("valid_from")==null || !instant(a.get("valid_from")).isAfter(now))
    .filter(a -> a.get("valid_to")==null || instant(a.get("valid_to")).isAfter(now)).count();
  var editable=state.get("tenant") instanceof Map<?,?> tenant
    && ("ACTIVE".equals(tenant.get("status")) || "PROVISIONING".equals(tenant.get("status")));
  var expired=new HashSet<Object>();
  var approvable=new HashSet<Object>();
  for(var invite:invitations) {
   var expiry=instant(invite.get("expires_at"));
   if(expiry!=null && !expiry.isAfter(now) && Set.of("PENDING","APPROVAL_REQUIRED","READY").contains(invite.get("state")))
    expired.add(invite.get("id"));
   else if(editable && "APPROVAL_REQUIRED".equals(invite.get("state"))
     && invite.get("maker_issuer") instanceof String issuer && !issuer.isBlank()
     && invite.get("maker_subject") instanceof String subject && !subject.isBlank()
     && !viewer.equals(new ActorIdentity(issuer,subject)))
    approvable.add(invite.get("id"));
  }
  // A truncated snapshot cannot establish that an administrator is the last one.
  return new ActionHints(editable,current>1 || admins.size()>=201,expired,approvable);
 }
 private static Map<String,Object> overview(Map<String,Object> state,ActionHints actions) {
  var members=rows(state,"memberships");
  var admins=rows(state,"administrators");
  var invites=rows(state,"invitations");
  var orgs=rows(state,"organizations").stream().filter(org -> "ACTIVE".equals(org.get("status"))).toList();
  var operations=rows(state,"operations");
  var result=new HashMap<String,Object>();
  result.put("members",activeCount(members));
  result.put("admins",activeCount(admins));
  result.put("organizations",orgs);
  result.put("invites",invites.size()+(invites.size()>=201?"+":""));
  result.put("initialState",invites.stream().filter(row -> Boolean.TRUE.equals(row.get("initial")) && !"REVOKED".equals(row.get("state")))
    .map(row -> actions.expiredInvites().contains(row.get("id")) ? "EXPIRED" : String.valueOf(row.get("state"))).findFirst().orElse(""));
  result.put("memberNames",names(members,"display_name"));
  result.put("inviteEmails",names(invites,"email"));
  result.put("orgNames",names(rows(state,"organizations"),"name"));
  result.put("approvalCount",rows(state,"approvals").size()
      +invites.stream().filter(i -> "APPROVAL_REQUIRED".equals(i.get("state")) && !actions.expiredInvites().contains(i.get("id"))).count());
  result.put("reviewCount",state.get("operationHealth") instanceof Map<?,?> health && health.get("manualReview") instanceof Number count
    ? count : operations.stream().filter(op -> "RECONCILIATION_REQUIRED".equals(op.get("state"))).count());
  result.put("limited",List.of("memberships","administrators","invitations","operations","access","approvals","attempts")
    .stream().anyMatch(key -> state.get(key) instanceof List<?> list && list.size()>=201));
  result.put("recentInvites",invites.stream().limit(4).toList());
  result.put("recentActivity",rows(state,"audit").stream().limit(4).toList());
  return result;
 }
 public static class FormKeys {public UUID next() {return UUID.randomUUID();}}
 @PostMapping("/administration/tenants/{id}/commands")
 public String command(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,Authentication authentication,HttpServletRequest request,HttpServletResponse response,Model model,RedirectAttributes redirect) {
  Map<String,Object> fields=new LinkedHashMap<>();request.getParameterMap().forEach((key,values) -> {if(values.length!=1) throw new IllegalArgumentException("Duplicate administration field");if(!Set.of("commandKey","expectedRevision","action","_csrf").contains(key))fields.put(key,values[0]);});
  if(fields.size()>10||fields.values().stream().anyMatch(v -> String.valueOf(v).length()>1000))throw new IllegalArgumentException("Administration fields are too large");
  TenantOnboarding.Command command;
  try {command=new TenantOnboarding.Command(UUID.fromString(request.getParameter("commandKey")),Long.parseLong(request.getParameter("expectedRevision")),request.getParameter("action"),fields);}
  catch(RuntimeException error) {throw new IllegalArgumentException("Command identity/revision required");}
  return execute(id,actor(user,authentication),command,request.getSession(),response,model,redirect);
 }
 private record Retry(ActorIdentity owner,UUID tenant,TenantOnboarding.Command command,Instant expires) {}
 private String execute(UUID tenant,TenantOnboarding.Actor actor,TenantOnboarding.Command command,HttpSession session,HttpServletResponse response,Model model,RedirectAttributes redirect) {
  try {
   onboarding.command(actor,tenant,command);
   String section=switch(command.action()) {
    case "INVITE","INITIAL_INVITE","APPROVE_INVITE","REVOKE_INVITE","RESEND_INVITE" -> "invite";
    case "REQUEST_ACCESS","APPROVE_ACCESS","REJECT_ACCESS","REVOKE_ACCESS","REVOKE_MEMBERSHIP","REVOKE_ADMINISTRATOR" -> "members";
    case "CREATE_ORGANIZATION","ORGANIZATION_STATUS" -> "organizations";
    case "RETRY_OPERATION" -> "operations";
    default -> "capacity";
   };
   String feedback=switch(command.action()) {
    case "INVITE","INITIAL_INVITE" -> "Invitation recorded. Check its status below for any approval or setup steps.";
    case "RESEND_INVITE" -> "Resend requested. Check account setup before requesting another email.";
    case "APPROVE_INVITE" -> "Invitation approved. Account setup is queued.";
    case "REVOKE_INVITE" -> "Invitation revoked.";
    case "REQUEST_ACCESS" -> "Access requested. Another administrator must review it.";
    case "RETRY_OPERATION" -> "Retry requested. Check the updated setup status below.";
    default -> "Changes saved.";
   };
   redirect.addFlashAttribute("tenantFeedback",feedback);
   return "redirect:/administration/tenants/"+tenant+"/manage#"+section;
  }
  catch(ResponseStatusException error) {
   session.setAttribute("tenantOnboardingRetry",new Retry(actor.identity(),tenant,command,Instant.now().plusSeconds(900)));
   response.setStatus(error.getStatusCode().value());model.addAttribute("setupError",error.getReason());model.addAttribute("tenantId",tenant);model.addAttribute("commandKey",command.commandKey());return "administration/onboarding-retry";
  }
 }
 @PostMapping("/administration/tenants/{id}/retry")
 public String retry(@PathVariable UUID id,@RequestParam UUID commandKey,@AuthenticationPrincipal OidcUser user,Authentication authentication,HttpSession session,HttpServletResponse response,Model model,HttpServletRequest request,RedirectAttributes redirect) {
  only(request,Set.of("commandKey","_csrf"));var actor=actor(user,authentication);Object saved=session.getAttribute("tenantOnboardingRetry");
  if(!(saved instanceof Retry retry)||!retry.owner().equals(actor.identity())||!retry.tenant().equals(id)||!retry.command().commandKey().equals(commandKey)||!retry.expires().isAfter(Instant.now()))
   throw new ResponseStatusException(HttpStatus.CONFLICT,"The retained command expired. Review tenant status and audit before starting another command");
  return execute(id,actor,retry.command(),session,response,model,redirect);
 }
 @GetMapping("/administration/reauthenticate")
 public String reauthenticate(@RequestParam(defaultValue="/administration") String returnTo,HttpSession session) {
  if(!(Set.of("/administration","/onboarding","/platform/setup","/platform/tenants").contains(returnTo)||returnTo.matches("/administration/tenants/[a-fA-F0-9-]{36}/manage")))
   throw new IllegalArgumentException("Choose a safe administrative return destination");
  session.setAttribute("administrativeFreshReturn",returnTo);return "redirect:/oauth2/authorization/keycloak?fresh=true";
 }
 @GetMapping("/administration/tenants/{id}/records")
 public String records(@PathVariable UUID id,@RequestParam(defaultValue="memberships") String collection,@RequestParam(defaultValue="") String query,@RequestParam(required=false) UUID before,
  @AuthenticationPrincipal OidcUser user,Authentication authentication,Model model) {
  var actor=actor(user,authentication);
  var state=onboarding.snapshot(actor,id);
  var page=onboarding.records(actor,id,collection,query,before,25);
  model.addAttribute("state",state);
  model.addAttribute("page",page);
  model.addAttribute("actions",actions(state,"invitations".equals(collection)?rows(page,"records"):List.of(),actor.identity()));
  model.addAttribute("collection",collection);model.addAttribute("query",query);model.addAttribute("keys",new FormKeys());model.addAttribute("collections",List.of("memberships","invitations","administrators","access","approvals","operations","attempts","audit"));
  model.addAttribute("bundles",List.of("REQUESTER","READER","AUTHOR","TESTER","RELEASE_APPROVER","PUBLISHER","AUTHORITY_MANAGER","AUDITOR"));return "administration/onboarding-records";
 }
 @GetMapping("/api/v1/administration/tenants/{id}/records") @ResponseBody
 public Object recordsApi(@PathVariable UUID id,@RequestParam(defaultValue="memberships") String collection,@RequestParam(required=false) String query,@RequestParam(required=false) UUID before,@RequestParam(defaultValue="25") int limit,
  @AuthenticationPrincipal OidcUser user,Authentication authentication) {return onboarding.records(actor(user,authentication),id,collection,query,before,limit);}
 @GetMapping("/onboarding")
 public String invitations(@AuthenticationPrincipal OidcUser user,Authentication authentication,Model model) {
  model.addAttribute("enabled",onboarding.enabled());model.addAttribute("keys",new FormKeys());
  model.addAttribute("invitations",onboarding.enabled()?onboarding.invitations(actor(user,authentication)):List.of());return "administration/my-invitations";
 }
 @PostMapping("/onboarding/accept")
 public String accept(@RequestParam UUID invitationId,@RequestParam UUID commandKey,@AuthenticationPrincipal OidcUser user,Authentication authentication,HttpServletRequest request) {
  only(request,Set.of("invitationId","commandKey","_csrf"));onboarding.accept(actor(user,authentication),invitationId,commandKey);return "redirect:/onboarding";
 }
 @GetMapping("/api/v1/administration/tenants/{id}/onboarding") @ResponseBody
 public Map<String,Object> snapshotApi(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,Authentication authentication) {return onboarding.snapshot(actor(user,authentication),id);}
 @GetMapping("/api/v1/administration/tenants/{id}/directory") @ResponseBody
 public Object directoryApi(@PathVariable UUID id,@RequestParam String email,@AuthenticationPrincipal OidcUser user,Authentication authentication) {return onboarding.directory(actor(user,authentication),id,email);}
 @PostMapping(value="/api/v1/administration/tenants/{id}/commands",consumes="application/json") @ResponseBody
 public Map<String,Object> commandApi(@PathVariable UUID id,@RequestBody String body,@AuthenticationPrincipal OidcUser user,Authentication authentication) {
  if(body==null||body.length()>15000)throw new IllegalArgumentException("Administration JSON is too large");TenantOnboarding.Command command;
  try {command=JSON.readValue(body,TenantOnboarding.Command.class);}catch(RuntimeException error){throw new IllegalArgumentException("Administration JSON does not match the strict contract");}
  return onboarding.command(actor(user,authentication),id,command);
 }
 @GetMapping("/api/v1/onboarding/invitations") @ResponseBody
 public Object invitationsApi(@AuthenticationPrincipal OidcUser user,Authentication authentication) {return onboarding.invitations(actor(user,authentication));}
 public record Acceptance(UUID invitationId,UUID commandKey) {}
 @PostMapping(value="/api/v1/onboarding/accept",consumes="application/json") @ResponseBody
 public Object acceptApi(@RequestBody String body,@AuthenticationPrincipal OidcUser user,Authentication authentication) {
  if(body==null||body.length()>2048)throw new IllegalArgumentException("Acceptance JSON is too large");Acceptance command;
  try {command=JSON.readValue(body,Acceptance.class);}catch(RuntimeException error){throw new IllegalArgumentException("Acceptance contract is invalid");}
  if(command==null)throw new IllegalArgumentException("Acceptance command required");return onboarding.accept(actor(user,authentication),command.invitationId(),command.commandKey());
 }
 private static void only(HttpServletRequest request,Set<String> keys) {request.getParameterMap().forEach((key,values) -> {if(!keys.contains(key)||values.length!=1)throw new IllegalArgumentException("Unexpected or duplicate field");});}
}
