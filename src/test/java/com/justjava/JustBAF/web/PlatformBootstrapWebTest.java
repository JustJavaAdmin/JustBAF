package com.justjava.justbaf.web;

import com.justjava.justbaf.OfflineIdentityConfiguration;
import com.justjava.justbaf.config.SecurityConfig;
import com.justjava.justbaf.administration.api.PlatformBootstrap;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@WebMvcTest(PlatformBootstrapController.class)
@Import({SecurityConfig.class,OfflineIdentityConfiguration.class})
class PlatformBootstrapWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean PlatformBootstrap bootstrap;
    @MockitoBean com.justjava.justbaf.security.api.SecurityDenials denials;
    @MockitoBean com.justjava.justbaf.tenant.api.WorkspaceAccess workspaces;
    @MockitoBean com.justjava.justbaf.security.api.ConfigurationAccess permissions;
    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor operator() {
        return oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid").claim("acr","qualified-mfa").claim("auth_time",java.time.Instant.now()))
            .authorities(() -> "ROLE_JUSTBAF_PLATFORM_ADMIN");
    }
    @Test void pageDoesNotRequireBusinessMembershipAndShowsReview() throws Exception {
        when(bootstrap.readiness(any())).thenReturn(new PlatformBootstrap.Readiness("READY"));
        mvc.perform(get("/platform/setup").with(operator())).andExpect(status().isOk())
            .andExpect(content().string(containsString("Review and activate your platform entitlement")));
    }
    @Test void missingCsrfAndAnonymousCannotConsume() throws Exception {
        mvc.perform(post("/api/v1/platform/bootstrap").with(operator()).contentType("application/json").content("{}"))
            .andExpect(status().isForbidden());
        mvc.perform(get("/platform/setup")).andExpect(status().is3xxRedirection());verifyNoInteractions(bootstrap);
    }
    @Test void apiDerivesActorFromOidcAndReplaysWith200() throws Exception {
        UUID key=UUID.randomUUID(),entitlement=UUID.randomUUID();
        when(bootstrap.consume(any(),eq(key))).thenReturn(new PlatformBootstrap.Result(entitlement,true));
        mvc.perform(post("/api/v1/platform/bootstrap").with(operator()).with(csrf()).contentType("application/json")
            .content("{\"commandKey\":\""+key+"\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.entitlementId").value(entitlement.toString()));
        verify(bootstrap).consume(argThat(a -> a.identity().issuer().equals("https://identity.example.invalid") && a.platformEligible() && a.acr().equals("qualified-mfa")),eq(key));
    }
    @Test void htmlUncertainResultRetainsSameKeyAndStatus() throws Exception {
        UUID key=UUID.randomUUID();when(bootstrap.consume(any(),eq(key))).thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Review setup status"));
        mvc.perform(post("/platform/setup").with(operator()).with(csrf()).param("commandKey",key.toString()))
            .andExpect(status().isServiceUnavailable()).andExpect(content().string(containsString(key.toString())))
            .andExpect(content().string(containsString("Setup result needs review")));
    }
    @Test void apiRejectsUnknownDuplicateAndTrailingFieldsBeforeCommand() throws Exception {
        String key=UUID.randomUUID().toString();
        for(String body:java.util.List.of("{\"commandKey\":\""+key+"\",\"subject\":\"victim\"}",
            "{\"commandKey\":\""+key+"\",\"commandKey\":\""+key+"\"}","{\"commandKey\":\""+key+"\"} {}"))
            mvc.perform(post("/api/v1/platform/bootstrap").with(operator()).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isUnprocessableEntity());
        verifyNoInteractions(bootstrap);
    }
    @Test void formActorInjectionIsRejectedBeforeCommand() throws Exception {
        mvc.perform(post("/platform/setup").with(operator()).with(csrf()).param("commandKey",UUID.randomUUID().toString()).param("subject","victim"))
            .andExpect(status().isUnprocessableEntity());verifyNoInteractions(bootstrap);
    }
}
