package com.justjava.justbaf.web;

import com.justjava.justbaf.administration.api.*;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import jakarta.servlet.http.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.*;
import java.util.*;

@Controller
public class PlatformTenantsController {
    private static final String DRAFTS="platformTenantSetupDrafts";
    private static final tools.jackson.databind.json.JsonMapper JSON=tools.jackson.databind.json.JsonMapper.builder()
        .enable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .enable(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
    private final PlatformTenants tenants;
    public PlatformTenantsController(PlatformTenants tenants) {this.tenants=tenants;}
    private PlatformBootstrap.Principal actor(OidcUser user,Authentication authentication) {
        return new PlatformBootstrap.Principal(WorkspaceSession.identity(user),authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_JUSTBAF_PLATFORM_ADMIN")),
            user.getIdToken().getClaimAsString("acr"),user.getIdToken().getClaimAsInstant("auth_time"));
    }
    @GetMapping("/platform/tenants")
    public String inventory(@AuthenticationPrincipal OidcUser user,Authentication authentication,Model model,
            @RequestParam(defaultValue="") String query,@RequestParam(defaultValue="") String status,
            @RequestParam(required=false) Instant before,@RequestParam(required=false) UUID beforeId) {
        model.addAttribute("enabled",tenants.enabled());model.addAttribute("query",query);model.addAttribute("status",status);
        if(tenants.enabled()) model.addAttribute("page",tenants.search(actor(user,authentication),empty(query),empty(status),before,beforeId,20));
        return "administration/tenants";
    }
    @GetMapping("/platform/tenants/{id}")
    public String detail(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,Authentication authentication,Model model) {
        model.addAttribute("detail",tenants.detail(actor(user,authentication),id));return "administration/tenant-detail";
    }
    private record Draft(ActorIdentity owner,PlatformTenants.Create command,Instant expiresAt,UUID reviewToken) {}
    @SuppressWarnings("unchecked") private Map<UUID,Draft> drafts(HttpSession session) {
        Map<UUID,Draft> drafts=(Map<UUID,Draft>)session.getAttribute(DRAFTS);
        if(drafts==null) {drafts=new LinkedHashMap<>();session.setAttribute(DRAFTS,drafts);}
        drafts.values().removeIf(d -> !d.expiresAt().isAfter(Instant.now()));return drafts;
    }
    private Draft draft(HttpSession session,UUID key,ActorIdentity owner) {
        synchronized(session) {
            Draft draft=drafts(session).get(key);
            if(draft==null || !draft.owner().equals(owner)) throw new ResponseStatusException(HttpStatus.CONFLICT,"This setup draft has expired or belongs to another session. Start a new setup or review tenant inventory.");
            return draft;
        }
    }
    private void choices(Model model) {
        model.addAttribute("timeZones",java.time.ZoneId.getAvailableZoneIds().stream().filter(z -> !z.startsWith("SystemV/")).sorted().toList());
        model.addAttribute("currencies",Currency.getAvailableCurrencies().stream().map(Currency::getCurrencyCode).sorted().toList());
    }
    @GetMapping("/platform/tenants/new")
    public String form(@AuthenticationPrincipal OidcUser user,Authentication authentication,HttpSession session,Model model,@RequestParam(required=false) UUID draft) {
        var principal=actor(user,authentication);tenants.search(principal,null,null,null,null,1);
        Draft current;
        synchronized(session) {
            if(draft==null) {
                UUID key=UUID.randomUUID();current=new Draft(principal.identity(),new PlatformTenants.Create(key,"","","MAIN","","UTC","","","",""),Instant.now().plusSeconds(1800),null);
                Map<UUID,Draft> saved=drafts(session);if(saved.size()>=5) saved.remove(saved.keySet().iterator().next());saved.put(key,current);
            } else current=draft(session,draft,principal.identity());
        }
        model.addAttribute("tenant",current.command());choices(model);return "administration/tenant-form";
    }
    @PostMapping("/platform/tenants/new/review")
    public String review(@AuthenticationPrincipal OidcUser user,Authentication authentication,HttpSession session,Model model,
                         @ModelAttribute("tenant") PlatformTenants.Create command,HttpServletRequest request,HttpServletResponse response) {
        only(request,Set.of("commandKey","tenantKey","tenantName","organizationCode","organizationName","timeZone","currency","administratorName","administratorEmail","reason","_csrf"));
        var principal=actor(user,authentication);tenants.search(principal,null,null,null,null,1);
        Draft old=draft(session,command.commandKey(),principal.identity());
        try {
            var normalized=tenants.validate(command);
            Draft reviewed=new Draft(principal.identity(),normalized,old.expiresAt(),UUID.randomUUID());
            synchronized(session) {drafts(session).put(normalized.commandKey(),reviewed);}
            model.addAttribute("tenant",normalized);model.addAttribute("reviewToken",reviewed.reviewToken());model.addAttribute("expiresAt",reviewed.expiresAt());return "administration/tenant-review";
        } catch(IllegalArgumentException error) {
            response.setStatus(422);model.addAttribute("setupError",error.getMessage());choices(model);return "administration/tenant-form";
        }
    }
    @PostMapping("/platform/tenants")
    public String confirm(@AuthenticationPrincipal OidcUser user,Authentication authentication,HttpSession session,Model model,
                          @RequestParam UUID commandKey,@RequestParam UUID reviewToken,HttpServletRequest request,HttpServletResponse response) {
        only(request,Set.of("commandKey","reviewToken","_csrf"));var principal=actor(user,authentication);Draft reviewed=draft(session,commandKey,principal.identity());
        if(reviewed.reviewToken()==null || !reviewed.reviewToken().equals(reviewToken)) throw new ResponseStatusException(HttpStatus.CONFLICT,"This draft changed in another tab. Review the current setup before saving");
        try {return "redirect:/platform/tenants/"+tenants.create(principal,reviewed.command()).tenantId();}
        catch(ResponseStatusException error) {
            response.setStatus(error.getStatusCode().value());model.addAttribute("setupError",error.getReason());model.addAttribute("tenant",reviewed.command());model.addAttribute("reviewToken",reviewed.reviewToken());model.addAttribute("expiresAt",reviewed.expiresAt());
            return "administration/tenant-review";
        }
    }
    @GetMapping("/api/v1/platform/tenants") @ResponseBody
    public PlatformTenants.Page searchApi(@AuthenticationPrincipal OidcUser user,Authentication authentication,
        @RequestParam(required=false) String query,@RequestParam(required=false) String status,
        @RequestParam(required=false) Instant before,@RequestParam(required=false) UUID beforeId,@RequestParam(defaultValue="20") int limit) {
        return tenants.search(actor(user,authentication),empty(query),empty(status),before,beforeId,limit);
    }
    @GetMapping("/api/v1/platform/tenants/{id}") @ResponseBody
    public PlatformTenants.Detail detailApi(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,Authentication authentication) {return tenants.detail(actor(user,authentication),id);}
    @PostMapping(value="/api/v1/platform/tenants",consumes="application/json") @ResponseBody
    public ResponseEntity<PlatformTenants.Created> createApi(@AuthenticationPrincipal OidcUser user,Authentication authentication,@RequestBody String body) {
        if(body==null || body.length()>10000) throw new IllegalArgumentException("Tenant setup JSON is missing or too large");
        PlatformTenants.Create command;
        try {command=JSON.readValue(body,PlatformTenants.Create.class);}catch(RuntimeException error) {throw new IllegalArgumentException("Tenant setup JSON does not match the expected contract");}
        var result=tenants.create(actor(user,authentication),command);
        return ResponseEntity.status(result.replayed()?200:201).location(java.net.URI.create("/api/v1/platform/tenants/"+result.tenantId())).body(result);
    }
    private static String empty(String value) {return value==null || value.isBlank()?null:value.strip();}
    private static void only(HttpServletRequest request,Set<String> names) {request.getParameterMap().forEach((name,values) -> {if(!names.contains(name)||values.length!=1) throw new IllegalArgumentException("Unexpected or duplicate tenant setup field");});}
}
