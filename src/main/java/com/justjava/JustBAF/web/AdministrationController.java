package com.justjava.justbaf.web;

import com.justjava.justbaf.administration.api.AdministrationAccess;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
public class AdministrationController {
    private final AdministrationAccess access;
    public AdministrationController(AdministrationAccess access) { this.access=access; }
    @GetMapping("/administration")
    public String index(@AuthenticationPrincipal OidcUser user, Authentication authentication, Model model) {
        model.addAttribute("administration",overview(user,authentication));
        return "administration/index";
    }
    @GetMapping("/api/v1/administration/access") @ResponseBody
    public AdministrationAccess.Overview overview(@AuthenticationPrincipal OidcUser user, Authentication authentication) {
        boolean platform=authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_JUSTBAF_PLATFORM_ADMIN"));
        boolean tenant=authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_JUSTBAF_TENANT_ADMIN"));
        return access.overview(WorkspaceSession.identity(user),platform,tenant);
    }
}
