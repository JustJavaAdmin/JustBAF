package com.justjava.justbaf.web;

import com.justjava.justbaf.OfflineIdentityConfiguration;
import com.justjava.justbaf.config.SecurityConfig;
import com.justjava.justbaf.administration.api.AdministrationAccess;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.List;
import java.util.UUID;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@WebMvcTest(AdministrationController.class)
@Import({SecurityConfig.class,OfflineIdentityConfiguration.class})
class AdministrationWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean AdministrationAccess access;
    @MockitoBean com.justjava.justbaf.security.api.SecurityDenials denials;
    @MockitoBean com.justjava.justbaf.tenant.api.WorkspaceAccess workspaces;
    @MockitoBean com.justjava.justbaf.security.api.ConfigurationAccess permissions;
    @Test void anonymousCannotReadAdministrativeAccess() throws Exception {
        mvc.perform(get("/api/v1/administration/access")).andExpect(status().is3xxRedirection());
        verifyNoInteractions(access);
    }
    @Test void entryWorksWithoutBusinessMembershipAndExplainsDisabledState() throws Exception {
        when(access.overview(any(),eq(false),eq(false))).thenReturn(new AdministrationAccess.Overview(false,false,false,false,List.of()));
        mvc.perform(get("/administration").with(oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid")))).andExpect(status().isOk())
            .andExpect(content().string(containsString("Administration is being prepared")));
    }
    @Test void pendingAssignmentDoesNotOfferProvisioningCommands() throws Exception {
        when(access.overview(any(),eq(false),eq(true))).thenReturn(new AdministrationAccess.Overview(true,false,true,false,List.of()));
        mvc.perform(get("/administration").with(oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid")).authorities(() -> "ROLE_JUSTBAF_TENANT_ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Awaiting administrator assignment")))
            .andExpect(content().string(containsString("/administration/reauthenticate?returnTo=/administration")));
    }
    @Test void deniedAdministratorCanRefreshIdentityWithoutReplayingAnAction() throws Exception {
        when(access.overview(any(),eq(false),eq(true))).thenThrow(
                new org.springframework.security.access.AccessDeniedException("Verification required"));
        mvc.perform(get("/administration").accept("text/html")
                .with(oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid"))
                .authorities(() -> "ROLE_JUSTBAF_TENANT_ADMIN")))
            .andExpect(status().isForbidden())
            .andExpect(content().string(containsString("/administration/reauthenticate?returnTo=/administration")))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("/workspace/workflows"))));
    }
    @Test void tenantLabelsAreEscaped() throws Exception {
        when(access.overview(any(),anyBoolean(),anyBoolean())).thenReturn(new AdministrationAccess.Overview(true,false,true,false,
            List.of(new AdministrationAccess.Tenant(UUID.randomUUID(),"<script>alert(1)</script>","ACTIVE"))));
        mvc.perform(get("/administration").with(oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid")))).andExpect(status().isOk())
            .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")));
    }
    @Test void requestCannotChooseActorOrEligibility() throws Exception {
        when(access.overview(any(),eq(false),eq(false))).thenReturn(new AdministrationAccess.Overview(true,false,false,false,List.of()));
        mvc.perform(get("/api/v1/administration/access").param("platformEligible","true").param("subject","someone-else").with(oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid"))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.platformAssigned").value(false));
        verify(access).overview(argThat(a -> !a.subject().equals("someone-else")),eq(false),eq(false));
    }
}
