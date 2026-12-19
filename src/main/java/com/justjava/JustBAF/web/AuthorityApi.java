package com.justjava.justbaf.web;

import com.justjava.justbaf.security.api.*;
import com.justjava.justbaf.tenant.api.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import java.math.BigDecimal;
import java.time.Instant;
import java.net.URI;
import java.util.*;
import java.util.function.Function;

@RestController
@RequestMapping("/api/v1/authority")
public class AuthorityApi {
    private final WorkspaceAccess workspaces;
    private final AuthorityService authority;
    public AuthorityApi(WorkspaceAccess workspaces,AuthorityService authority) {this.workspaces=workspaces;this.authority=authority;}
    public record GrantInput(UUID membershipId,String action,BigDecimal limitAmount,String currency,Instant validFrom,Instant validTo,String reason) {}
    public record RevokeInput(Long expectedRevision,String reason) {}
    @GetMapping("/grants")
    public List<AuthorityGrant> grants(@AuthenticationPrincipal OidcUser user,HttpSession session) {
        return scope(user,session,authority::grants);
    }
    @GetMapping("/members")
    public List<AuthorityService.Member> members(@RequestParam(defaultValue="") String query,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        return scope(user,session,s -> query.isBlank()?authority.members(s):authority.searchMembers(s,query));
    }
    @GetMapping("/grants/page")
    public AuthorityPage page(@RequestParam(defaultValue="") String query,@RequestParam(required=false) UUID before,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        return scope(user,session,s -> authority.searchGrants(s,query,before));
    }
    @PostMapping(value="/grants",consumes="application/json")
    public ResponseEntity<AuthorityGrant> grant(@RequestBody String body,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var i=ConfigurationJson.read(body,GrantInput.class);
        var saved=scope(user,session,s -> authority.grant(s,i.membershipId(),i.action(),i.limitAmount(),i.currency(),i.validFrom(),i.validTo(),i.reason()));
        return ResponseEntity.created(URI.create("/api/v1/authority/grants")).body(saved);
    }
    @PostMapping(value="/grants/{id}/revocation",consumes="application/json")
    public ResponseEntity<Void> revoke(@PathVariable UUID id,@RequestBody String body,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var i=ConfigurationJson.read(body,RevokeInput.class);
        if(i.expectedRevision()==null) throw new IllegalArgumentException("Expected revision is required");
        scope(user,session,s -> {authority.revoke(s,id,i.expectedRevision(),i.reason());return null;});
        return ResponseEntity.noContent().build();
    }
    private <T> T scope(OidcUser user,HttpSession session,Function<TenantScope,T> work) {
        return workspaces.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),work);
    }
}
