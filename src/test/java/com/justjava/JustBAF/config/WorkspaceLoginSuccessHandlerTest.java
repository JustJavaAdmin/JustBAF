package com.justjava.justbaf.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import static org.assertj.core.api.Assertions.*;

class WorkspaceLoginSuccessHandlerTest {
    MockHttpServletResponse login(String path,String method,MockHttpServletRequest request) throws Exception {
        request.setMethod(method);request.setRequestURI(path);request.setServerName("trusted.invalid");
        var response=new MockHttpServletResponse();new HttpSessionRequestCache().saveRequest(request,response);
        new WorkspaceLoginSuccessHandler().onAuthenticationSuccess(request,response,new TestingAuthenticationToken("operator","unused"));return response;
    }
    @Test void setupGetResumesWithoutMembershipSelection() throws Exception {
        var request=new MockHttpServletRequest();assertThat(login("/platform/setup","GET",request).getRedirectedUrl()).isEqualTo("/platform/setup");
        assertThat(request.getSession().getAttribute("returnTo")).isNull();
    }
    @Test void administrativeGetSupportsContextPath() throws Exception {
        var request=new MockHttpServletRequest();request.setContextPath("/baf");
        assertThat(login("/baf/administration","GET",request).getRedirectedUrl()).isEqualTo("/baf/administration");
    }
    @Test void tenantDraftGetResumesWithQueryAndNoWorkspaceSelection() throws Exception {
        var request=new MockHttpServletRequest();String draft=java.util.UUID.randomUUID().toString();request.setQueryString("draft="+draft);
        assertThat(login("/platform/tenants/new","GET",request).getRedirectedUrl()).startsWith("/platform/tenants/new?draft="+draft);
        assertThat(request.getSession().getAttribute("returnTo")).isNull();
    }
    @Test void tenantCreationPostIsNeverReplayed() throws Exception {
        assertThat(login("/platform/tenants","POST",new MockHttpServletRequest()).getRedirectedUrl()).isEqualTo("/dashboard");
    }
    @Test void setupPostIsNeverReplayed() throws Exception {
        assertThat(login("/platform/setup","POST",new MockHttpServletRequest()).getRedirectedUrl()).isEqualTo("/dashboard");
    }
    @Test void businessDestinationIsApplicationRelativeUnderContextPath() throws Exception {
        var request=new MockHttpServletRequest();request.setContextPath("/baf");
        assertThat(login("/baf/workspace/services","GET",request).getRedirectedUrl()).isEqualTo("/baf/dashboard");
        assertThat(request.getSession().getAttribute("returnTo")).isEqualTo("/workspace/services?continue");
    }
    @Test void businessDestinationStillRequiresWorkspaceSelection() throws Exception {
        var request=new MockHttpServletRequest();assertThat(login("/workspace/services","GET",request).getRedirectedUrl()).isEqualTo("/dashboard");
        assertThat(request.getSession().getAttribute("returnTo")).isEqualTo("/workspace/services?continue");
    }
}
