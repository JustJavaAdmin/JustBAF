package com.justjava.justbaf.web;

import com.justjava.justbaf.OfflineIdentityConfiguration;
import com.justjava.justbaf.config.SecurityConfig;
import com.justjava.justbaf.expense.api.ExpenseOperations;
import com.justjava.justbaf.expense.api.ExpenseRequest;
import com.justjava.justbaf.security.api.SecurityDenials;
import com.justjava.justbaf.tenant.api.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.assertj.core.api.Assertions.assertThat;

@WebMvcTest({DashboardController.class,WorkspaceController.class,SessionHelpController.class})
@Import({SecurityConfig.class,OfflineIdentityConfiguration.class,ProblemHandler.class})
class WebSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired ClientRegistrationRepository clients;
    @MockitoBean WorkspaceAccess access;
    @MockitoBean ExpenseOperations expenses;
    @MockitoBean SecurityDenials denials;
    @MockitoBean com.justjava.justbaf.security.api.ConfigurationAccess permissions;
    private final UUID membership=UUID.randomUUID();
    private final TenantScope scope=new TenantScope(UUID.randomUUID(),UUID.randomUUID(),membership,UUID.randomUUID());

    @BeforeEach @SuppressWarnings("unchecked") void scope() {
        when(access.inScope(any(),eq(membership),any())).thenAnswer(invocation ->
                ((Function<TenantScope,?>)invocation.getArgument(2)).apply(scope));
    }

    @Test void landingIsPublicAndHasNoPrivateMetrics() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(content().string(containsString("Open your workspace")))
                .andExpect(content().string(containsString("Join your organization")))
                .andExpect(header().string("Content-Security-Policy",containsString("frame-ancestors 'none'")));
        verifyNoInteractions(access,expenses);
    }

    @Test void logoutEndsLocalSessionBeforeNavigatingToKeycloakUnderStrictFormPolicy() throws Exception {
        var session = new MockHttpSession();
        session.setAttribute("membershipId", membership);
        var response = mvc.perform(post("/logout").session(session).with(csrf())
                        .with(oidcLogin().clientRegistration(clients.findByRegistrationId("keycloak"))
                                .idToken(token -> token.tokenValue("sample-id-token"))))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(header().string("Content-Security-Policy",containsString("form-action 'self'")))
                .andExpect(header().string("Cache-Control",containsString("no-store")))
                .andExpect(header().string("Referrer-Policy","no-referrer"))
                .andExpect(content().contentTypeCompatibleWith("text/html"))
                .andReturn().getResponse();
        assertThat(session.isInvalid()).isTrue();
        String html = org.springframework.web.util.UriUtils.decode(response.getContentAsString(), java.nio.charset.StandardCharsets.UTF_8);
        String target = "https://identity.example.invalid/logout?id_token_hint=sample-id-token&amp;post_logout_redirect_uri=http://localhost/";
        assertThat(html).contains("http-equiv=\"refresh\" content=\"0;url=" + target + "\"",
                "href=\"" + target + "\"").doesNotContain("<script");
    }

    @Test void logoutRequiresCsrfAndFallsBackToThePublicPageWithoutAnOidcSession() throws Exception {
        var session = new MockHttpSession();
        mvc.perform(post("/logout").session(session).with(oidcLogin())).andExpect(status().isForbidden());
        assertThat(session.isInvalid()).isFalse();
        mvc.perform(post("/logout").with(csrf())).andExpect(redirectedUrl("/"));
    }
    @Test void safeTaskDestinationContinuesAfterWorkspaceSelection() throws Exception {
        String target="/workspace/workflows/"+UUID.randomUUID();
        mvc.perform(post("/workspace/select").with(oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid"))).with(csrf()).sessionAttr("returnTo",target).param("membershipId",membership.toString()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl(target)).andExpect(request().sessionAttributeDoesNotExist("returnTo"));
        mvc.perform(post("/workspace/select").with(oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid"))).with(csrf()).sessionAttr("returnTo","https://foreign.invalid").param("membershipId",membership.toString()))
                .andExpect(redirectedUrl("/workspace/services"));
    }
    @Test void csrfBrowserRecoveryIsPublicAndDoesNotReplayTheCommand() throws Exception {
        mvc.perform(post("/workspace/select").accept("text/html").with(oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid"))).param("membershipId",membership.toString()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/session/help"));
        mvc.perform(get("/session/help")).andExpect(status().isOk()).andExpect(content().string(containsString("not been automatically retried")));
        verifyNoInteractions(access,expenses);
    }
    @Test void privateRoutesRequireSignInAndWritesRequireCsrf() throws Exception {
        mvc.perform(get("/workspace/requests")).andExpect(status().is3xxRedirection());
        mvc.perform(post("/workspace/select").with(oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid"))).param("membershipId",membership.toString()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(access);
    }
    @Test void foreignWorkspaceSelectionIsDeniedAndRecorded() throws Exception {
        UUID foreign=UUID.randomUUID();
        when(access.inScope(any(),eq(foreign),any())).thenThrow(new AccessDeniedException("Foreign membership"));
        mvc.perform(post("/workspace/select").with(oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid"))).with(csrf()).param("membershipId",foreign.toString()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verify(denials).record(anyString(),anyString(),eq("/workspace/select"),any());
    }
    @Test void catalogueAndEmptyRequestsRender() throws Exception {
        when(expenses.available(scope)).thenReturn(true);
        when(expenses.requests(scope)).thenReturn(List.of());
        mvc.perform(get("/workspace/catalogue").with(oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid"))).sessionAttr("membershipId",membership))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Expense approval")));
        mvc.perform(get("/workspace/requests").with(oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid"))).sessionAttr("membershipId",membership))
                .andExpect(status().isOk()).andExpect(content().string(containsString("A clear desk")));
    }
    @Test void formValidationPreservesInputAndRejectsProtectedFields() throws Exception {
        mvc.perform(post("/workspace/expenses").with(oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid"))).with(csrf()).sessionAttr("membershipId",membership)
                        .param("purpose","Train fare").param("amount","-1").param("idempotencyKey",UUID.randomUUID().toString()))
                .andExpect(status().isOk()).andExpect(view().name("expense-form"))
                .andExpect(content().string(containsString("Train fare")));
        mvc.perform(post("/workspace/expenses").with(oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid"))).with(csrf()).sessionAttr("membershipId",membership)
                        .param("purpose","Train fare").param("amount","25.00").param("currency","USD")
                        .param("idempotencyKey",UUID.randomUUID().toString()))
                .andExpect(status().isUnprocessableEntity());
        verifyNoInteractions(expenses);
    }
    @Test void taskDetailEscapesUntrustedBusinessTextAndRendersDecisionForm() throws Exception {
        UUID requestId=UUID.randomUUID();
        when(expenses.request(scope,requestId)).thenReturn(new ExpenseRequest(requestId,"<script>alert(1)</script>",
                new BigDecimal("25000.00"),"NGN","PENDING",0,"task-1",true,Instant.parse("2026-12-18T10:00:00Z")));
        mvc.perform(get("/workspace/requests/"+requestId).with(oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid"))).sessionAttr("membershipId",membership))
                .andExpect(status().isOk()).andExpect(content().string(containsString("&lt;script&gt;")))
                .andExpect(content().string(containsString("Confirm decision")));
    }

    @Test void invalidDecisionPreservesReviewFormAndExplainsFailure() throws Exception {
        UUID id=UUID.randomUUID();
        when(expenses.request(scope,id)).thenReturn(new ExpenseRequest(id,"Train fare",BigDecimal.TEN,"NGN","PENDING",0,"task-1",true,Instant.now()));
        doThrow(new IllegalArgumentException("A rejection reason is required"))
                .when(expenses).complete(eq(scope),eq(id),any());
        mvc.perform(post("/workspace/requests/"+id+"/complete")
                        .with(oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid"))).with(csrf())
                        .sessionAttr("membershipId",membership).param("action","REJECT").param("comments","")
                        .param("expectedRevision","0").param("idempotencyKey",UUID.randomUUID().toString()))
                .andExpect(status().isOk()).andExpect(view().name("request-detail"))
                .andExpect(content().string(containsString("A rejection reason is required")));
    }
}
