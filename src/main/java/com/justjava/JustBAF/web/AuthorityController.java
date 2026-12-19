package com.justjava.justbaf.web;

import com.justjava.justbaf.security.api.*;
import com.justjava.justbaf.tenant.api.*;
import jakarta.servlet.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;

@Controller
@RequestMapping("/admin/authority")
public class AuthorityController {
    private final WorkspaceAccess workspaces;private final AuthorityService authority;
    private final com.justjava.justbaf.commands.api.OnceCommands commands;
    public AuthorityController(WorkspaceAccess workspaces,AuthorityService authority,com.justjava.justbaf.commands.api.OnceCommands commands) {this.workspaces=workspaces;this.authority=authority;this.commands=commands;}
    @GetMapping
    public String home(@RequestParam(defaultValue="") String query,@RequestParam(defaultValue="") String memberQuery,@RequestParam(required=false) UUID before,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        model.addAttribute("query",query);model.addAttribute("memberQuery",memberQuery);model.addAttribute("before",before);
        return render(user,session,model,Map.of(),null);
    }
    @PostMapping("/grants")
    public String grant(@RequestParam Map<String,String> input,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model,HttpServletResponse response) {
        try {
            var member=UUID.fromString(input.getOrDefault("membershipId",""));var amount=new BigDecimal(input.getOrDefault("limitAmount",""));
            var from=instant(input.get("validFrom"));var until=instant(input.get("validTo"));var key=UUID.fromString(input.getOrDefault("commandKey",""));
            var data=new TreeMap<>(input);data.remove("_csrf");
            return "redirect:"+scope(user,session,s -> commands.execute(s,key,"authority.manage","authority.grant",ConfigurationJson.write(data),() -> {
                authority.grant(s,member,input.get("action"),amount,input.get("currency"),from,until,input.get("reason"));return "/admin/authority?created";}));
        } catch(IllegalArgumentException ex) {
            response.setStatus(422);return render(user,session,model,input,message(ex));
        }
    }
    @PostMapping("/grants/{id}/revocation")
    public String revoke(@PathVariable UUID id,@RequestParam long expectedRevision,@RequestParam String reason,
                         @AuthenticationPrincipal OidcUser user,HttpSession session,Model model,HttpServletResponse response) {
        try {
            scope(user,session,s -> {authority.revoke(s,id,expectedRevision,reason);return null;});
            return "redirect:/admin/authority?revoked";
        } catch(IllegalArgumentException ex) {
            model.addAttribute("revokeId",id);model.addAttribute("revocationReason",reason);
            response.setStatus(422);return render(user,session,model,Map.of(),message(ex));
        } catch(ResponseStatusException ex) {
            model.addAttribute("revokeId",id);model.addAttribute("revocationReason",reason);
            response.setStatus(ex.getStatusCode().value());return render(user,session,model,Map.of(),ex.getReason());
        }
    }
    private String render(OidcUser user,HttpSession session,Model model,Map<String,String> input,String error) {
        scope(user,session,s -> {
            var page=authority.searchGrants(s,(String)model.getAttribute("query"),(UUID)model.getAttribute("before"));
            if(page==null) page=new AuthorityPage(authority.grants(s),null);
            model.addAttribute("grants",page.items());model.addAttribute("nextCursor",page.nextCursor());
            var members=authority.searchMembers(s,(String)model.getAttribute("memberQuery"));
            model.addAttribute("members",members);return null;});
        model.addAttribute("input",input);model.addAttribute("error",error);
        model.addAttribute("commandKey",UUID.randomUUID());
        model.addAttribute("defaultStart",java.time.LocalDateTime.ofInstant(Instant.now(),java.time.ZoneOffset.UTC).withNano(0).toString());return "authority/home";
    }
    private static Instant instant(String value) {
        if(value==null || value.isBlank()) return null;
        try {try {return Instant.parse(value);} catch(java.time.format.DateTimeParseException first) {return java.time.LocalDateTime.parse(value).toInstant(java.time.ZoneOffset.UTC);}} catch(java.time.format.DateTimeParseException ex) {throw new IllegalArgumentException("Use a full UTC timestamp, for example 2026-12-18T09:00:00Z");}
    }
    private static String message(IllegalArgumentException ex) {
        return ex instanceof NumberFormatException || ex.getMessage()==null || ex.getMessage().startsWith("Invalid UUID")
                ?"Choose a member and enter a valid amount.":ex.getMessage();
    }
    private <T> T scope(OidcUser user,HttpSession session,Function<TenantScope,T> work) {
        return workspaces.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),work);
    }
}
