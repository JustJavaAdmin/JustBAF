package com.justjava.justbaf.web;

import com.justjava.justbaf.identity.api.IdentityProvisioner;
import org.springframework.test.context.TestContextManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Read-only tenant UI snapshots. The mocked directory never contacts Keycloak. */
public final class TenantScreenFixtures {
    private static final String TENANT = "ROLE_JUSTBAF_TENANT_ADMIN";
    private static final String PLATFORM = "ROLE_JUSTBAF_PLATFORM_ADMIN";
    private static final String EXISTING = "amara@example.invalid";
    private static final String NEW = "daniel@example.invalid";
    private static final String ISSUER = "https://identity.example.invalid";

    private TenantScreenFixtures() {}

    public static void render(Path output) throws Exception {
        Files.createDirectories(output);
        var screens = new TenantOnboardingWebTest();
        var context = new TestContextManager(TenantOnboardingWebTest.class);
        context.beforeTestClass();
        try {
            context.prepareTestInstance(screens);
            var state = screens.snapshot();
            var tenant = screens.tenant;
            var org = screens.resource;
            var invite = UUID.randomUUID();
            var member = Map.of("id", UUID.randomUUID(), "display_name", "Amara Okafor",
                    "organization_id", org.toString(), "status", "ACTIVE");
            state.put("tenant", Map.of("id", tenant, "name", "JustJava", "status", "ACTIVE", "revision", 6));
            state.put("organizations", List.of(Map.of("id", org, "name", "JustJava Head Office", "code", "HQ", "status", "ACTIVE")));
            state.put("memberships", List.of(member));
            state.put("administrators", List.of(Map.of("id", UUID.randomUUID(), "display_name", "Amara Okafor", "status", "ACTIVE")));
            state.put("access", List.of(Map.of("id", UUID.randomUUID(), "display_name", "Amara Okafor", "bundle", "REQUESTER")));
            state.put("approvals", List.of());
            state.put("invitations", List.of(Map.of("id", invite, "name", "Amara Okafor", "email", EXISTING,
                    "initial", true, "administrator", true, "state", "ACCEPTED", "bundle", "REQUESTER",
                    "expires_at", "2027-01-01T11:28:53+01:00")));
            state.put("operations", List.of(Map.of("id", UUID.randomUUID(), "invitation_id", invite.toString(),
                    "kind", "PROVISION", "state", "SUCCEEDED", "stage", "DONE", "attempts", 1, "last_code", "EMAIL_REQUESTED")));
            state.put("audit", List.of(event("ACTIVATE", "Initial setup complete", "2026-12-24T12:45:00Z"),
                    event("INITIAL_INVITE", "Assign first administrator", "2026-12-24T12:20:00Z"),
                    event("QUOTAS", "Set account limits", "2026-12-24T12:00:00Z")));
            when(screens.onboarding.snapshot(any(), eq(tenant))).thenReturn(state);
            when(screens.onboarding.directory(any(), eq(tenant), eq(NEW))).thenReturn(List.of());
            when(screens.onboarding.directory(any(), eq(tenant), eq(EXISTING))).thenReturn(List.of(
                    new IdentityProvisioner.Candidate("sample-subject", "amara.okafor", EXISTING)));
            when(screens.onboarding.records(any(), eq(tenant), eq("memberships"), eq("Amara"), isNull(), eq(25)))
                    .thenReturn(Map.of("records", List.of(member), "nextBefore", UUID.randomUUID().toString()));
            String path = "/administration/tenants/" + tenant;
            capture(output, screens.mvc, get(path + "/manage"), TENANT, "tenant.html");
            capture(output, screens.mvc, get(path + "/manage").param("email", NEW), TENANT, "tenant-lookup.html");
            capture(output, screens.mvc, get(path + "/manage").param("email", EXISTING), TENANT, "tenant-found.html");
            capture(output, screens.mvc, get(path + "/records").param("query", "Amara"), TENANT, "tenant-records.html");

            state.put("tenant", Map.of("id", tenant, "name", "JustJava", "status", "PROVISIONING", "revision", 2));
            state.put("setup", Map.of("administrator_name", "Amara Okafor", "administrator_email", EXISTING));
            for (String key : List.of("memberships", "administrators", "access", "invitations", "operations", "audit")) {
                state.put(key, List.of());
            }
            capture(output, screens.mvc, get(path + "/manage").param("email", EXISTING), PLATFORM, "initial.html");
        } finally {
            InterfaceFixtures.closeContext(context);
        }
    }

    private static Map<String, Object> event(String action, String reason, String occurredAt) {
        return Map.of("action", action, "reason", reason, "occurred_at", occurredAt,
                "issuer", ISSUER, "subject", "sample-operator", "command_key", UUID.randomUUID());
    }

    private static void capture(Path output, MockMvc mvc, MockHttpServletRequestBuilder request,
                                String role, String file) throws Exception {
        var user = oidcLogin().idToken(token -> token.issuer(ISSUER).claim("name", "Amara Okafor")
                .claim("acr", "mfa").claim("auth_time", Instant.now())).authorities(() -> role);
        String html = mvc.perform(request.with(user)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Files.writeString(output.resolve(file), html, StandardCharsets.UTF_8);
    }
}
