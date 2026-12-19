package com.justjava.justbaf.web;

import com.justjava.justbaf.OfflineIdentityConfiguration;
import com.justjava.justbaf.config.SecurityConfig;
import com.justjava.justbaf.security.api.*;
import com.justjava.justbaf.tenant.api.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.access.AccessDeniedException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@WebMvcTest({AuthorityController.class,AuthorityApi.class})
@Import({SecurityConfig.class,OfflineIdentityConfiguration.class,ProblemHandler.class})
class AuthorityWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean WorkspaceAccess access;
    @MockitoBean AuthorityService authority;
    @MockitoBean ConfigurationAccess permissions;
    @MockitoBean SecurityDenials denials;
    @MockitoBean com.justjava.justbaf.commands.api.OnceCommands commands;
    private final UUID member=UUID.randomUUID(),holder=UUID.randomUUID(),grantId=UUID.randomUUID();
    private final TenantScope scope=new TenantScope(UUID.randomUUID(),UUID.randomUUID(),member,UUID.randomUUID());
    private AuthorityGrant grant;
    @BeforeEach @SuppressWarnings("unchecked") void fixture() {
        when(access.inScope(any(),eq(member),any())).thenAnswer(i -> ((Function<TenantScope,?>)i.getArgument(2)).apply(scope));
        when(permissions.permits(scope,"authority.manage")).thenReturn(true);
        grant=new AuthorityGrant(grantId,holder,"<script>Holder</script>","expense.approve",new BigDecimal("25000.1234"),"NGN",Instant.parse("2026-01-01T00:00:00Z"),null,"ACTIVE",0);
        when(authority.grants(scope)).thenReturn(List.of(grant));
        when(authority.members(scope)).thenReturn(List.of(new AuthorityService.Member(holder,"<script>Holder</script>")));
    }
    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor user() {
        return oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid"));
    }
    @Test void registerEscapesNamesAndIncludesReasonRevisionAndCsrf() throws Exception {
        mvc.perform(get("/admin/authority").with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isOk()).andExpect(content().string(containsString("&lt;script&gt;Holder&lt;/script&gt;")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("name=\"expectedRevision\"")))
                .andExpect(content().string(containsString("25000.1234")));
    }
    @Test void commandsRequireCsrfAndApiRejectsUnknownFields() throws Exception {
        mvc.perform(post("/api/v1/authority/grants").with(user()).sessionAttr("membershipId",member).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/authority/grants").with(user()).with(csrf()).sessionAttr("membershipId",member)
                        .contentType("application/json").content("{\"tenantId\":\"foreign\"}"))
                .andExpect(status().isUnprocessableEntity());
        verify(authority,never()).grant(any(),any(),any(),any(),any(),any(),any(),any());
    }
    @Test void apiParsesExactDecimalsAndUtcInstants() throws Exception {
        when(authority.grant(eq(scope),eq(holder),eq("expense.approve"),eq(new BigDecimal("25000.1234")),eq("NGN"),eq(grant.validFrom()),isNull(),eq("Approved responsibility"))).thenReturn(grant);
        String body="{\"membershipId\":\""+holder+"\",\"action\":\"expense.approve\",\"limitAmount\":25000.1234,\"currency\":\"NGN\",\"validFrom\":\"2026-01-01T00:00:00Z\",\"reason\":\"Approved responsibility\"}";
        mvc.perform(post("/api/v1/authority/grants").with(user()).with(csrf()).sessionAttr("membershipId",member).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(grantId.toString()));
    }
    @Test void revocationRequiresExplicitRevisionAndForwardsScopedCommand() throws Exception {
        mvc.perform(post("/api/v1/authority/grants/"+grantId+"/revocation").with(user()).with(csrf()).sessionAttr("membershipId",member)
                        .contentType("application/json").content("{\"reason\":\"Ended\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/v1/authority/grants/"+grantId+"/revocation").with(user()).with(csrf()).sessionAttr("membershipId",member)
                        .contentType("application/json").content("{\"expectedRevision\":0,\"reason\":\"Ended\"}"))
                .andExpect(status().isNoContent());
        verify(authority).revoke(scope,grantId,0,"Ended");
    }
    @Test void deniedRegisterDoesNotExposeGrants() throws Exception {
        when(authority.grants(scope)).thenThrow(new AccessDeniedException("Denied"));
        mvc.perform(get("/api/v1/authority/grants").with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
    @Test void invalidFormRetainsInputAndRendersRecoverableError() throws Exception {
        mvc.perform(post("/admin/authority/grants").with(user()).with(csrf()).sessionAttr("membershipId",member)
                        .param("membershipId",holder.toString()).param("action","expense.approve").param("limitAmount","not-a-number"))
                .andExpect(status().isUnprocessableEntity()).andExpect(content().string(containsString("Review your change")))
                .andExpect(content().string(containsString("expense.approve")));
    }
}
