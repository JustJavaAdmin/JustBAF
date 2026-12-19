package com.justjava.justbaf.web;

import com.justjava.justbaf.audit.api.*;
import com.justjava.justbaf.security.api.ConfigurationAccess;
import com.justjava.justbaf.tenant.api.WorkspaceAccess;
import jakarta.servlet.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@Controller
public class AuditController {
    private final WorkspaceAccess workspaces;private final AuditReader audit;private final ConfigurationAccess permissions;
    public AuditController(WorkspaceAccess workspaces,AuditReader audit,ConfigurationAccess permissions) {
        this.workspaces=workspaces;this.audit=audit;this.permissions=permissions;
    }
    @GetMapping("/admin/audit")
    public String home(@RequestParam Map<String,String> filters,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model,HttpServletResponse response) {
        model.addAttribute("filters",filters);
        try {
            var page=workspaces.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),s -> {
                permissions.require(s,"audit.read");return audit.search(s,AuditParameters.parse(filters));
            });
            model.addAttribute("page",page);
        } catch(IllegalArgumentException ex) {
            // A failed read transaction is closed before rendering a recoverable error.
            response.setStatus(422);model.addAttribute("page",new AuditPage(List.of(),null));model.addAttribute("error",ex.getMessage());
        }
        return "audit/home";
    }
}
