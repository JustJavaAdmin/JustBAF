package com.justjava.justbaf.web;

import com.justjava.justbaf.audit.api.*;
import com.justjava.justbaf.tenant.api.WorkspaceAccess;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
public class AuditApi {
    private final WorkspaceAccess workspaces;private final AuditReader audit;
    public AuditApi(WorkspaceAccess workspaces,AuditReader audit) {this.workspaces=workspaces;this.audit=audit;}
    @GetMapping("/api/v1/audit/events")
    public AuditPage events(@RequestParam Map<String,String> filters,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        return workspaces.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),s -> audit.search(s,AuditParameters.parse(filters)));
    }
    @GetMapping("/api/v1/audit/options")
    public AuditOptions options(@RequestParam(defaultValue="") String memberSearch,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        return workspaces.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),s -> audit.options(s,memberSearch));
    }
}
