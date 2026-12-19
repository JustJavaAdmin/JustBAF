package com.justjava.justbaf.web;

import com.justjava.justbaf.OfflineIdentityConfiguration;
import com.justjava.justbaf.config.SecurityConfig;
import com.justjava.justbaf.audit.api.*;
import com.justjava.justbaf.security.api.*;
import com.justjava.justbaf.tenant.api.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.access.AccessDeniedException;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@WebMvcTest({AuditController.class,AuditApi.class})
@Import({SecurityConfig.class,OfflineIdentityConfiguration.class,ProblemHandler.class})
class AuditWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean WorkspaceAccess access;
    @MockitoBean AuditReader audit;
    @MockitoBean ConfigurationAccess permissions;
    @MockitoBean SecurityDenials denials;
    private final UUID member=UUID.randomUUID(),eventId=UUID.randomUUID(),correlation=UUID.randomUUID();
    private final TenantScope scope=new TenantScope(UUID.randomUUID(),UUID.randomUUID(),member,UUID.randomUUID());
    private final Instant from=Instant.parse("2026-12-18T00:00:00Z");
    @BeforeEach @SuppressWarnings("unchecked") void fixture() {
        when(access.inScope(any(),eq(member),any())).thenAnswer(i -> ((Function<TenantScope,?>)i.getArgument(2)).apply(scope));
        when(permissions.permits(scope,"audit.read")).thenReturn(true);
        when(audit.search(eq(scope),any())).thenReturn(new AuditPage(List.of(new AuditEvent(eventId,from,member,"<script>Actor</script>","AuthorityRevoked","<script>Resource</script>","REVOKED",correlation)),"next-page"));
    }
    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor user() {
        return oidcLogin().idToken(t -> t.issuer("https://identity.example.invalid"));
    }
    @Test void explorerEscapesEvidenceAndPreservesSearchWhenPaging() throws Exception {
        mvc.perform(get("/admin/audit").param("action","AuthorityRevoked").with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isOk()).andExpect(content().string(containsString("&lt;script&gt;Actor&lt;/script&gt;")))
                .andExpect(content().string(containsString("&lt;script&gt;Resource&lt;/script&gt;")))
                .andExpect(content().string(containsString("cursor=next-page")))
                .andExpect(content().string(containsString("action=AuthorityRevoked")))
                .andExpect(content().string(containsString("Business audit trail")));
    }
    @Test void emptySearchExplainsRecovery() throws Exception {
        when(audit.search(eq(scope),any())).thenReturn(new AuditPage(List.of(),null));
        mvc.perform(get("/admin/audit").with(user()).sessionAttr("membershipId",member)).andExpect(status().isOk())
                .andExpect(content().string(containsString("No matching events")));
    }
    @Test void apiForwardsTypedScopedFiltersWithoutTakingTenantFromClient() throws Exception {
        mvc.perform(get("/api/v1/audit/events").param("tenantId","foreign").param("action","AuthorityRevoked")
                        .param("resourceId","grant-1").param("actorId",member.toString()).param("correlationId",correlation.toString())
                        .param("from",from.toString()).param("until",from.plusSeconds(3600).toString()).param("limit","10")
                        .with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isOk()).andExpect(jsonPath("$.events[0].id").value(eventId.toString()))
                .andExpect(jsonPath("$.events[0].payload").doesNotExist());
        verify(audit).search(scope,new AuditQuery("AuthorityRevoked","grant-1",member,correlation,from,from.plusSeconds(3600),10,null));
    }
    @Test void invalidDatesIdsAndLimitsAreRejectedBeforeQuerying() throws Exception {
        for(var pair:List.of(Map.entry("limit","101"),Map.entry("limit","0"),Map.entry("limit","many"),Map.entry("from","yesterday"),Map.entry("actorId","unknown")))
            mvc.perform(get("/api/v1/audit/events").param(pair.getKey(),pair.getValue()).with(user()).sessionAttr("membershipId",member))
                    .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/audit/events").param("from",from.toString()).param("until",from.toString()).with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isUnprocessableEntity());
        verify(audit,never()).search(any(),any());
    }
    @Test void deniedAuditDoesNotExposeEvents() throws Exception {
        when(audit.search(eq(scope),any())).thenThrow(new AccessDeniedException("Denied"));
        mvc.perform(get("/api/v1/audit/events").with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        doThrow(new AccessDeniedException("Denied")).when(permissions).require(scope,"audit.read");
        mvc.perform(get("/admin/audit").with(user()).sessionAttr("membershipId",member)).andExpect(status().isForbidden());
    }
    @Test void invalidBrowserFilterRetainsEscapedInputAndOffersReset() throws Exception {
        mvc.perform(get("/admin/audit").param("from","invalid").param("action","<script>").with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isUnprocessableEntity()).andExpect(content().string(containsString("Review your filters")))
                .andExpect(content().string(containsString("&lt;script&gt;")))
                .andExpect(content().string(containsString("Clear filters")));
    }
}
