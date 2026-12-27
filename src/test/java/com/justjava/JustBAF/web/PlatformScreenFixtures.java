package com.justjava.justbaf.web;

import com.justjava.justbaf.administration.api.AdministrationAccess;
import com.justjava.justbaf.administration.api.PlatformTenants;
import org.springframework.test.context.TestContextManager;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Manual visual checks only. All data comes from the offline WebMvcTest collaborators. */
public final class PlatformScreenFixtures {
    private static final String PLATFORM = "ROLE_JUSTBAF_PLATFORM_ADMIN";
    private static final String TENANT = "ROLE_JUSTBAF_TENANT_ADMIN";
    private static final UUID SAMPLE = UUID.fromString("00000000-0000-4000-8000-000000000001");

    private PlatformScreenFixtures() {}

    public static void render(Path output) throws Exception {
        Files.createDirectories(output);
        administration(output);
        tenants(output);
        var setup = new PlatformBootstrapWebTest();
        var manager = new TestContextManager(PlatformBootstrapWebTest.class);
        manager.beforeTestClass();
        try {
            manager.prepareTestInstance(setup);
            when(setup.bootstrap.readiness(any())).thenReturn(
                    new com.justjava.justbaf.administration.api.PlatformBootstrap.Readiness("READY"));
            capture(output, setup.mvc, "/platform/setup", PLATFORM, "bootstrap.html");
        } finally { InterfaceFixtures.closeContext(manager); }
    }

    private static void administration(Path output) throws Exception {
        var screens = new AdministrationWebTest();
        var context = new TestContextManager(AdministrationWebTest.class);
        context.beforeTestClass();
        try {
            context.prepareTestInstance(screens);
            var assignment = new AdministrationAccess.Tenant(SAMPLE, "JustJava", "ACTIVE");
            when(screens.access.overview(any(), eq(false), eq(true)))
                    .thenReturn(new AdministrationAccess.Overview(true, false, true, false, List.of(assignment)));
            when(screens.access.overview(any(), eq(true), eq(false)))
                    .thenReturn(new AdministrationAccess.Overview(true, true, false, true, List.of()));
            capture(output, screens.mvc, "/administration", TENANT, "administration-tenant.html");
            capture(output, screens.mvc, "/administration", PLATFORM, "administration-platform.html");
        } finally {
            InterfaceFixtures.closeContext(context);
        }
    }

    private static void tenants(Path output) throws Exception {
        var screens = new PlatformTenantsWebTest();
        var context = new TestContextManager(PlatformTenantsWebTest.class);
        context.beforeTestClass();
        try {
            context.prepareTestInstance(screens);
            screens.fixture();
            var sample = new PlatformTenants.Tenant(SAMPLE, "justjava", "JustJava", "ACTIVE", 6,
                    Instant.parse("2026-12-20T10:00:00Z"), UUID.randomUUID(), "ACTIVE");
            var pending = new PlatformTenants.Tenant(UUID.randomUUID(), "oakline", "Oakline Group",
                    "PROVISIONING", 2, Instant.parse("2026-12-22T12:30:00Z"), UUID.randomUUID(), "INVITED");
            var ready = new PlatformTenants.Tenant(UUID.randomUUID(), "maple", "Maple Industries",
                    "PROVISIONING", 3, Instant.parse("2026-12-21T09:15:00Z"), UUID.randomUUID(), "READY");
            when(screens.tenants.search(any(), any(), any(), any(), any(), eq(20)))
                    .thenReturn(new PlatformTenants.Page(List.of(pending, ready, sample), null, null));
            when(screens.tenants.detail(any(), eq(pending.id())))
                    .thenReturn(new PlatformTenants.Detail(pending, "Oakline Head Office", "MAIN", "Africa/Lagos",
                            "NGN", "Sample Administrator", "administrator@example.invalid"));
            capture(output, screens.mvc, "/platform/tenants", PLATFORM, "platform-tenants.html");
            capture(output, screens.mvc, "/platform/tenants/new", PLATFORM, "platform-new.html");
            var session = new org.springframework.mock.web.MockHttpSession();
            var draft = screens.form(session);
            var review = screens.review(session, draft.commandKey(), "Atlas").getResponse();
            org.junit.jupiter.api.Assertions.assertEquals(200,review.getStatus());
            Files.writeString(output.resolve("platform-review.html"), review.getContentAsString(StandardCharsets.UTF_8));
            capture(output, screens.mvc, "/platform/tenants/" + pending.id(), PLATFORM, "platform-detail.html");
        } finally {
            InterfaceFixtures.closeContext(context);
        }
    }

    private static void capture(Path output, MockMvc mvc, String route, String role, String filename) throws Exception {
        var identity = oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid")
                        .subject("sample-operator").claim("name", "Sample Administrator")
                        .claim("acr", "mfa").claim("auth_time", Instant.now()))
                .authorities(() -> role);
        var response = mvc.perform(get(route).with(identity)).andExpect(status().isOk()).andReturn().getResponse();
        Files.writeString(output.resolve(filename), response.getContentAsString(StandardCharsets.UTF_8));
    }
}
