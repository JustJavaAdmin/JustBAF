package com.justjava.justbaf.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import com.justjava.justbaf.tenant.api.WorkspaceAccess;
import jakarta.servlet.http.HttpSession;
import java.util.UUID;

@Controller
public class DashboardController {
    private final WorkspaceAccess access;

    public DashboardController(WorkspaceAccess access) { this.access = access; }

    @GetMapping("/")
    public String root() {
        return "landing";
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal OidcUser user, Model model) {
        model.addAttribute("memberships", access.memberships(WorkspaceSession.identity(user)));
        return "workspaces";
    }

    @PostMapping("/workspace/select")
    public String select(@AuthenticationPrincipal OidcUser user, @RequestParam UUID membershipId,
                         HttpSession session) {
        access.inScope(WorkspaceSession.identity(user), membershipId, scope -> null);
        session.setAttribute("membershipId", membershipId);
        access.memberships(WorkspaceSession.identity(user)).stream().filter(m -> m.id().equals(membershipId))
                .findFirst().ifPresent(m -> session.setAttribute("workspaceName",m.tenantName()+" / "+m.organizationName()));
        Object destination=session.getAttribute("returnTo");session.removeAttribute("returnTo");
        if(destination instanceof String path && (path.startsWith("/workspace/") || path.startsWith("/admin/")) && !path.contains("\\") && !path.contains("\r") && !path.contains("\n")) return "redirect:"+path;
        return "redirect:/workspace/services";
    }
}
