package com.justjava.justbaf.web;

import com.justjava.justbaf.audit.api.AuditEvent;
import com.justjava.justbaf.audit.api.AuditPage;
import com.justjava.justbaf.expense.api.ExpenseRequest;
import com.justjava.justbaf.release.api.ReleaseVersion;
import com.justjava.justbaf.security.api.AuthorityGrant;
import com.justjava.justbaf.security.api.AuthorityService;
import com.justjava.justbaf.tenant.api.TenantScope;
import com.justjava.justbaf.workflow.api.WorkflowPage;
import com.justjava.justbaf.workflow.api.WorkflowSummary;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.test.context.TestContextManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Renders GET responses using the same offline security configuration and mocks as the MVC tests. */
final class BusinessScreenFixtures {
    private static final Instant WHEN = Instant.parse("2026-12-18T09:30:00Z");

    static void render(Path output) throws Exception {
        Files.createDirectories(output);
        withContext(new ConfigurationWebTest(), test -> {
            test.fixture();
            TenantScope scope = scope(test);
            var draft = test.releases.drafts(scope).getFirst();
            var instance = test.workflows.instances(scope).getFirst();
            var schema = test.objects.schemas(scope).getFirst();
            var form = test.objects.forms(scope).getFirst();
            when(test.releases.versions(scope, "travel")).thenReturn(List.of(new ReleaseVersion(instance.process(), true)));
            var page = new WorkflowPage(List.of(
                    new WorkflowSummary(instance.id(), "Travel approval", 1, WHEN, "PENDING", true),
                    new WorkflowSummary(UUID.randomUUID(), "Equipment request", 2, WHEN.minusSeconds(86400), "APPROVED", false)), null);
            when(test.workflows.summaries(scope, null, false)).thenReturn(page);
            Screens screen = new Screens(output, test.mvc, scope);
            screen.save("services", "/workspace/services");
            screen.save("workflows", "/workspace/workflows");
            screen.save("workflow-start", "/workspace/services/travel/start");
            screen.save("workflow-detail", "/workspace/workflows/" + instance.id());
            screen.save("configuration", "/admin/configuration");
            screen.save("schema", "/admin/configuration/schemas/new");
            screen.save("form-designer", "/admin/configuration/forms/new?schema=" + schema.id());
            screen.save("inspector", "/admin/configuration/forms/" + form.id());
            screen.save("package", "/admin/configuration/packages/new");
            screen.save("package-review", "/admin/configuration/packages/" + draft.id());
            screen.save("package-edit", "/admin/configuration/packages/" + draft.id() + "/edit");
            screen.save("versions", "/admin/configuration/packages/travel/versions");
            when(test.objects.schemas(scope)).thenThrow(new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "The configuration changed. Review the latest version."));
            screen.save("configuration-error", "/admin/configuration",409);
        });
        withContext(new AuditWebTest(), test -> {
            test.fixture();
            TenantScope scope = scope(test);
            var event = new AuditEvent(UUID.randomUUID(), WHEN, scope.actorId(), "Sample reviewer",
                    "AuthorityRevoked", "grant-102", "REVOKED", scope.correlationId());
            when(test.audit.search(eq(scope), any())).thenReturn(new AuditPage(List.of(event), null));
            new Screens(output, test.mvc, scope).save("audit", "/admin/audit");
        });
        withContext(new AuthorityWebTest(), test -> {
            test.fixture();
            TenantScope scope = scope(test);
            UUID holder = UUID.randomUUID();
            var grant = new AuthorityGrant(UUID.randomUUID(), holder, "Sample reviewer", "expense.approve",
                    new BigDecimal("25000.00"), "NGN", WHEN, null, "ACTIVE", 0);
            when(test.authority.grants(scope)).thenReturn(List.of(grant));
            when(test.authority.searchMembers(scope, "")).thenReturn(List.of(new AuthorityService.Member(holder, "Sample reviewer")));
            new Screens(output, test.mvc, scope).save("authority", "/admin/authority");
        });
        withContext(new WebSecurityTest(), test -> {
            test.scope();
            TenantScope scope = scope(test);
            var claim = new ExpenseRequest(UUID.randomUUID(), "Travel to client workshop", new BigDecimal("4500.00"),
                    "NGN", "PENDING", 1, "review", true, WHEN);
            when(test.expenses.available(scope)).thenReturn(true);
            when(test.expenses.requests(scope)).thenReturn(List.of(claim));
            when(test.expenses.request(scope, claim.id())).thenReturn(claim);
            Screens screen = new Screens(output, test.mvc, scope);
            screen.save("expense-service", "/workspace/catalogue");
            screen.save("expenses", "/workspace/requests");
            screen.save("expense-form", "/workspace/expenses/new");
            screen.save("expense-review", "/workspace/requests/" + claim.id());
        });
    }

    private static TenantScope scope(Object test) {
        return (TenantScope) ReflectionTestUtils.getField(test, "scope");
    }

    @FunctionalInterface private interface Renderer<T> { void render(T instance) throws Exception; }

    private static <T> void withContext(T instance, Renderer<T> renderer) throws Exception {
        var manager = new TestContextManager(instance.getClass());
        manager.beforeTestClass();
        try {
            manager.prepareTestInstance(instance);
            renderer.render(instance);
        } finally {
            InterfaceFixtures.closeContext(manager);
        }
    }

    private record Screens(Path output, MockMvc mvc, TenantScope scope) {
        void save(String file, String route) throws Exception {
            save(file,route,200);
        }
        void save(String file, String route, int expected) throws Exception {
            var user = oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid").claim("name","Sample employee"));
            var response = mvc.perform(get(route).with(user).sessionAttr("membershipId", scope.actorId()))
                    .andExpect(status().is(expected)).andReturn().getResponse();
            Files.writeString(output.resolve(file + ".html"), response.getContentAsString(StandardCharsets.UTF_8));
        }
    }
}
