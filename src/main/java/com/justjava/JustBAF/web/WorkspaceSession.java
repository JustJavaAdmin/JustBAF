package com.justjava.justbaf.web;

import com.justjava.justbaf.tenant.api.ActorIdentity;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.util.UUID;

final class WorkspaceSession {
    private WorkspaceSession() {}
    static ActorIdentity identity(OidcUser user) {
        return new ActorIdentity(user.getIssuer().toString(), user.getSubject());
    }
    static UUID selected(HttpSession session) {
        Object id = session.getAttribute("membershipId");
        return id instanceof UUID uuid ? uuid : null;
    }
}
