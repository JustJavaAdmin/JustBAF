package com.justjava.justbaf.web;

import com.justjava.justbaf.OfflineIdentityConfiguration;
import com.justjava.justbaf.config.SecurityConfig;
import com.justjava.justbaf.administration.api.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;
import java.time.Instant;
import java.util.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@WebMvcTest(PlatformTenantsController.class)
@Import({SecurityConfig.class,OfflineIdentityConfiguration.class})
class PlatformTenantsWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean PlatformTenants tenants;
    @MockitoBean com.justjava.justbaf.security.api.SecurityDenials denials;
    @MockitoBean com.justjava.justbaf.tenant.api.WorkspaceAccess workspaces;
    @MockitoBean com.justjava.justbaf.security.api.ConfigurationAccess permissions;
    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor operator() {
        return oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid").claim("acr","mfa").claim("auth_time",Instant.now())).authorities(() -> "ROLE_JUSTBAF_PLATFORM_ADMIN");
    }
    @BeforeEach void fixture() {
        when(tenants.enabled()).thenReturn(true);
        when(tenants.search(any(),any(),any(),any(),any(),anyInt())).thenReturn(new PlatformTenants.Page(List.of(),null,null));
        when(tenants.validate(any())).thenAnswer(i -> i.getArgument(0));
    }
    PlatformTenants.Create form(MockHttpSession session) throws Exception {
        return (PlatformTenants.Create)mvc.perform(get("/platform/tenants/new").with(operator()).session(session))
            .andExpect(status().isOk()).andReturn().getModelAndView().getModel().get("tenant");
    }
    org.springframework.test.web.servlet.MvcResult review(MockHttpSession session,UUID key,String name) throws Exception {
        return mvc.perform(post("/platform/tenants/new/review").with(operator()).with(csrf()).session(session)
            .param("commandKey",key.toString()).param("tenantKey","atlas").param("tenantName",name).param("organizationCode","MAIN").param("organizationName","Main organization")
            .param("timeZone","UTC").param("currency","NGN").param("administratorName","Administrator").param("administratorEmail","admin@example.invalid").param("reason","Approved request"))
            .andReturn();
    }
    @Test void anonymousAndMissingCsrfCannotCreate() throws Exception {
        mvc.perform(get("/platform/tenants")).andExpect(status().is3xxRedirection());
        mvc.perform(post("/api/v1/platform/tenants").with(operator()).contentType("application/json").content("{}"))
            .andExpect(status().isForbidden());verifyNoInteractions(tenants);
    }
    @Test void twoStepReviewConfirmsOnlyServerHeldPayload() throws Exception {
        var session=new MockHttpSession();var initial=form(session);var result=review(session,initial.commandKey(),"Atlas");
        org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isEqualTo(200);
        UUID token=(UUID)result.getModelAndView().getModel().get("reviewToken");UUID target=UUID.randomUUID();
        verify(tenants,never()).create(any(),any());
        when(tenants.create(any(),any())).thenReturn(new PlatformTenants.Created(target,UUID.randomUUID(),false));
        mvc.perform(post("/platform/tenants").with(operator()).with(csrf()).session(session).param("commandKey",initial.commandKey().toString()).param("reviewToken",token.toString()))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/platform/tenants/"+target));
        verify(tenants).create(argThat(a -> a.platformEligible() && a.identity().issuer().equals("https://identity.example.invalid")),argThat(c -> c.tenantName().equals("Atlas") && c.administratorEmail().equals("admin@example.invalid")));
    }
    @Test void changedReviewInAnotherTabCannotBeConfirmedByOldToken() throws Exception {
        var session=new MockHttpSession();var initial=form(session);var first=review(session,initial.commandKey(),"Atlas");
        UUID token=(UUID)first.getModelAndView().getModel().get("reviewToken");review(session,initial.commandKey(),"Changed tenant");
        mvc.perform(post("/platform/tenants").with(operator()).with(csrf()).session(session).param("commandKey",initial.commandKey().toString()).param("reviewToken",token.toString()))
            .andExpect(status().isConflict());verify(tenants,never()).create(any(),any());
    }
    @Test void unknownOrExpiredDraftAndActorInjectionNeverCreate() throws Exception {
        mvc.perform(post("/platform/tenants").with(operator()).with(csrf()).session(new MockHttpSession()).param("commandKey",UUID.randomUUID().toString()).param("reviewToken",UUID.randomUUID().toString()))
            .andExpect(status().isConflict());
        mvc.perform(post("/platform/tenants").with(operator()).with(csrf()).param("commandKey",UUID.randomUUID().toString()).param("reviewToken",UUID.randomUUID().toString()).param("subject","victim"))
            .andExpect(status().isUnprocessableEntity());verify(tenants,never()).create(any(),any());
    }
    @Test void uncertainResultPreservesReviewedInputAndSameCommandKey() throws Exception {
        var session=new MockHttpSession();var initial=form(session);var result=review(session,initial.commandKey(),"Atlas");UUID token=(UUID)result.getModelAndView().getModel().get("reviewToken");
        when(tenants.create(any(),any())).thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Retain the same command key"));
        mvc.perform(post("/platform/tenants").with(operator()).with(csrf()).session(session).param("commandKey",initial.commandKey().toString()).param("reviewToken",token.toString()))
            .andExpect(status().isServiceUnavailable()).andExpect(content().string(containsString(initial.commandKey().toString())))
            .andExpect(content().string(containsString(token.toString()))).andExpect(content().string(containsString("Atlas")));
    }
    @Test void inventoryEscapesLabelsAndPreservesFiltersWhenPaging() throws Exception {
        var tenant=new PlatformTenants.Tenant(UUID.randomUUID(),"atlas","<script>Atlas</script>","PROVISIONING",0,Instant.now(),UUID.randomUUID(),"WAITING_FOR_IDENTITY_PROVISIONING");
        when(tenants.search(any(),eq("Atlas"),eq("PROVISIONING"),any(),any(),eq(20))).thenReturn(new PlatformTenants.Page(List.of(tenant),tenant.createdAt(),tenant.id()));
        mvc.perform(get("/platform/tenants").with(operator()).param("query","Atlas").param("status","PROVISIONING"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("&lt;script&gt;Atlas&lt;/script&gt;")))
            .andExpect(content().string(containsString("Next page"))).andExpect(content().string(containsString("query=Atlas")));
    }
    @Test void disabledInventoryAndPendingDetailDescribeActualReadiness() throws Exception {
        when(tenants.enabled()).thenReturn(false);
        mvc.perform(get("/platform/tenants").with(operator())).andExpect(status().isOk()).andExpect(content().string(containsString("Tenant setup is disabled")));
        var tenant=new PlatformTenants.Tenant(UUID.randomUUID(),"atlas","Atlas","PROVISIONING",0,Instant.now(),UUID.randomUUID(),"WAITING_FOR_IDENTITY_PROVISIONING");
        when(tenants.detail(any(),eq(tenant.id()))).thenReturn(new PlatformTenants.Detail(tenant,"Main","MAIN","UTC","NGN","Admin","admin@example.invalid"));
        mvc.perform(get("/platform/tenants/"+tenant.id()).with(operator())).andExpect(status().isOk())
            .andExpect(content().string(containsString("Manage onboarding, capacity and access"))).andExpect(content().string(containsString("WAITING_FOR_IDENTITY_PROVISIONING")));
    }
    @Test void validationErrorPreservesEscapedFieldsAndDraftReference() throws Exception {
        var session=new MockHttpSession();var initial=form(session);
        when(tenants.validate(any())).thenThrow(new IllegalArgumentException("Tenant name is required"));
        var result=review(session,initial.commandKey(),"<script>invalid</script>");
        org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isEqualTo(422);
        org.assertj.core.api.Assertions.assertThat(result.getResponse().getContentAsString()).contains("&lt;script&gt;invalid&lt;/script&gt;",initial.commandKey().toString());
        verify(tenants,never()).create(any(),any());
    }
    @Test void anotherIdentityCannotResumeSameSessionDraft() throws Exception {
        var session=new MockHttpSession();var initial=form(session);
        mvc.perform(get("/platform/tenants/new").session(session).param("draft",initial.commandKey().toString())
            .with(oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid").subject("different-operator")).authorities(() -> "ROLE_JUSTBAF_PLATFORM_ADMIN")))
            .andExpect(status().isConflict());
    }
    @Test void apiIsStrictAndReturnsCreatedLocationWithoutAcceptingActor() throws Exception {
        UUID target=UUID.randomUUID();when(tenants.create(any(),any())).thenReturn(new PlatformTenants.Created(target,UUID.randomUUID(),false));
        var command=new PlatformTenants.Create(UUID.randomUUID(),"atlas","Atlas","MAIN","Main","UTC","NGN","Admin","admin@example.invalid","Request");
        String body=JsonMapper.builder().build().writeValueAsString(command);
        mvc.perform(post("/api/v1/platform/tenants").with(operator()).with(csrf()).contentType("application/json").content(body))
            .andExpect(status().isCreated()).andExpect(header().string("Location","/api/v1/platform/tenants/"+target));
        clearInvocations(tenants);
        for(String invalid:List.of(body.substring(0,body.length()-1)+",\"subject\":\"victim\"}",body+" {}",body.substring(0,body.length()-1)+",\"tenantName\":\"other\"}"))
            mvc.perform(post("/api/v1/platform/tenants").with(operator()).with(csrf()).contentType("application/json").content(invalid))
                .andExpect(status().isUnprocessableEntity());
        verify(tenants,never()).create(any(),any());
    }
}
