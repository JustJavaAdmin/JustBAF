package com.justjava.justbaf.web;

import com.justjava.justbaf.tenant.api.WorkspaceMembership;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestContextManager;
import org.springframework.test.web.servlet.MockMvc;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Generate offline views explicitly with mvn -Dtest=InterfaceFixtures test. No external logins or writes. */
class InterfaceFixtures {
    private static final Path OUTPUT = Path.of("target", "interface-fixtures");

    // Manual renders do not go through JUnit's after-method mock reset.
    // Do not give the next test a cached context containing fixture interactions.
    static void closeContext(TestContextManager manager) throws Exception {
        manager.getTestContext().markApplicationContextDirty(
                org.springframework.test.annotation.DirtiesContext.HierarchyMode.CURRENT_LEVEL);
        manager.afterTestClass();
    }

    @Test void render() throws Exception {
        Files.createDirectories(OUTPUT);
        personalPages();
        recoveryPages();
        PlatformScreenFixtures.render(OUTPUT);
        TenantScreenFixtures.render(OUTPUT);
        BusinessScreenFixtures.render(OUTPUT);
    }

    private void recoveryPages() throws Exception {
        var screens = new TenantOnboardingWebTest();
        var manager = new TestContextManager(TenantOnboardingWebTest.class);
        manager.beforeTestClass();
        try {
            manager.prepareTestInstance(screens);
            var operator = oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid"))
                    .authorities(() -> "ROLE_JUSTBAF_TENANT_ADMIN");
            var path = "/administration/tenants/" + screens.tenant;
            when(screens.onboarding.snapshot(any(),any())).thenThrow(
                    new org.springframework.security.access.AccessDeniedException("Verification required"));
            var denied = screens.mvc.perform(get(path + "/manage").with(operator).accept("text/html"))
                    .andExpect(status().isForbidden()).andReturn().getResponse();
            Files.writeString(OUTPUT.resolve("verify.html"),denied.getContentAsString(StandardCharsets.UTF_8));

            when(screens.onboarding.command(any(),any(),any())).thenThrow(
                    new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"We couldn’t confirm the change."));
            var retry = screens.mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .post(path + "/commands").with(operator)
                    .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                    .param("commandKey", UUID.randomUUID().toString()).param("action","QUOTAS")
                    .param("expectedRevision","3").param("reason","Offline review"))
                    .andExpect(status().isServiceUnavailable()).andReturn().getResponse();
            Files.writeString(OUTPUT.resolve("retry.html"),retry.getContentAsString(StandardCharsets.UTF_8));
        } finally { closeContext(manager); }
    }

    private void personalPages() throws Exception {
        var web = new WebSecurityTest();
        var context = new TestContextManager(WebSecurityTest.class);
        context.beforeTestClass();
        try {
            context.prepareTestInstance(web);
            capture(web.mvc, "/", "landing");
            capture(web.mvc, "/session/help", "help");
            when(web.access.memberships(any())).thenReturn(List.of());
            capture(web.mvc, "/dashboard", "empty");
            when(web.access.memberships(any())).thenReturn(List.of(
                new WorkspaceMembership(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                        "JustJava", "JustJava Head Office", "Sample employee"),
                new WorkspaceMembership(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                        "Maple Industries", "Operations", "Sample employee")));
            capture(web.mvc, "/dashboard", "workspaces");
            var logout = web.mvc.perform(post("https://sample.invalid:443/logout").secure(true).with(csrf())
                            .with(oidcLogin().clientRegistration(web.clients.findByRegistrationId("keycloak"))))
                    .andExpect(status().isOk()).andReturn().getResponse();
            Files.writeString(OUTPUT.resolve("logout.html"), logout.getContentAsString(StandardCharsets.UTF_8));
        } finally { closeContext(context); }

        var invites = new TenantOnboardingWebTest();
        context = new TestContextManager(TenantOnboardingWebTest.class);
        context.beforeTestClass();
        try {
            context.prepareTestInstance(invites);
            when(invites.onboarding.enabled()).thenReturn(true);
            when(invites.onboarding.invitations(any())).thenReturn(List.of());
            capture(invites.mvc, "/onboarding", "no-invitations");
            when(invites.onboarding.invitations(any())).thenReturn(List.of(
                Map.of("id", UUID.randomUUID(), "tenant", "JustJava", "organization", "JustJava Head Office", "administrator", false, "state", "READY"),
                Map.of("id", UUID.randomUUID(), "tenant", "Maple Industries", "organization", "Operations", "administrator", true, "state", "ACCEPTED")));
            capture(invites.mvc, "/onboarding", "invitations");
        } finally { closeContext(context); }
    }

    private void capture(MockMvc mvc, String url, String name) throws Exception {
        var request = get(url);
        if (!url.equals("/") && !url.equals("/session/help")) {
            request.with(oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid")
                    .subject("sample-person").claim("name","Sample employee")));
        }
        var response = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse();
        Files.writeString(OUTPUT.resolve(name+".html"), response.getContentAsString(StandardCharsets.UTF_8));
    }
}
