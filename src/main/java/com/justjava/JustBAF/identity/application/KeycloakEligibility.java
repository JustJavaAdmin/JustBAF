package com.justjava.justbaf.identity.application;

import com.justjava.justbaf.identity.api.IamEligibility;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.List;

@Service
public class KeycloakEligibility implements IamEligibility {
    private final KeycloakAdminSettings settings;
    private final RestClient tokenClient;
    private final RestClient adminClient;
    public KeycloakEligibility(KeycloakAdminSettings settings) {
        this.settings=settings;
        if (!settings.enabled()) { tokenClient=null; adminClient=null; return; }
        URI issuer=URI.create(settings.issuer());
        boolean local=settings.allowLoopbackHttp() && "http".equals(issuer.getScheme())
            && List.of("localhost","127.0.0.1","[::1]").contains(issuer.getHost());
        if ((!"https".equals(issuer.getScheme()) && !local) || issuer.getHost()==null || issuer.getUserInfo()!=null
                || issuer.getQuery()!=null || issuer.getFragment()!=null || settings.issuer().endsWith("/"))
            throw new IllegalArgumentException("Trusted IAM issuer must use HTTPS (explicit loopback HTTP is development only)");
        int marker=settings.issuer().lastIndexOf("/realms/");
        if (marker<0 || settings.issuer().substring(marker+8).contains("/") || settings.issuer().substring(marker+8).isBlank()
                || blank(settings.clientId()) || blank(settings.clientSecret()) || blank(settings.applicationClientUuid()))
            throw new IllegalArgumentException("IAM issuer, service credentials and application client UUID are required");
        java.util.UUID.fromString(settings.applicationClientUuid());
        var factory=new JdkClientHttpRequestFactory(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        tokenClient=RestClient.builder().requestFactory(factory).baseUrl(settings.issuer()).build();
        String admin=settings.issuer().substring(0,marker)+"/admin/realms/"+settings.issuer().substring(marker+8);
        adminClient=RestClient.builder().requestFactory(factory).baseUrl(admin).build();
    }
    private static boolean blank(String value) { return value==null || value.isBlank(); }
    KeycloakAdminSettings configuration() {return settings;}
    RestClient admin() {return adminClient;}
    String serviceToken() {
        if(!settings.enabled()) throw unavailable();
        try {
            var form=new LinkedMultiValueMap<String,String>();form.add("grant_type","client_credentials");form.add("client_id",settings.clientId());form.add("client_secret",settings.clientSecret());
            Map<?,?> token=tokenClient.post().uri("/protocol/openid-connect/token").contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(Map.class);
            if(token==null || !(token.get("access_token") instanceof String bearer) || bearer.isBlank()) throw unavailable();return bearer;
        } catch(RestClientException error) {throw unavailable();}
    }
    Map<?,?> user(ActorIdentity actor,String bearer) {
        if(!settings.enabled()) throw unavailable();
        if(!settings.issuer().equals(actor.issuer()) || actor.subject().contains("/") || actor.subject().contains("\\") || actor.subject().equals("..") || actor.subject().length()>255)
            throw new AccessDeniedException("Identity is outside the trusted IAM realm");
        try {
            Map<?,?> user=adminClient.get().uri(b -> b.pathSegment("users",actor.subject()).build()).headers(h -> h.setBearerAuth(bearer)).retrieve().body(Map.class);
            if(user==null || !Boolean.TRUE.equals(user.get("enabled")) || !actor.subject().equals(user.get("id"))) throw new AccessDeniedException("IAM account is not active");return user;
        } catch(org.springframework.web.client.HttpClientErrorException.NotFound deleted) {throw new AccessDeniedException("IAM account is no longer available");}
        catch(RestClientException error) {throw unavailable();}
    }
    private String requireRole(ActorIdentity actor,String roleName) {
        if(!settings.enabled()) throw unavailable();
        if(!settings.issuer().equals(actor.issuer()) || actor.subject().contains("/") || actor.subject().contains("\\") || actor.subject().equals("..") || actor.subject().length()>255)
            throw new AccessDeniedException("Identity is outside the trusted IAM realm");
        String bearer=serviceToken();user(actor,bearer);
        try {
            List<?> roles=adminClient.get().uri(b -> b.pathSegment("users",actor.subject(),"role-mappings","clients",settings.applicationClientUuid(),"composite").build())
                .headers(h -> h.setBearerAuth(bearer)).retrieve().body(List.class);
            if(roles==null || roles.stream().noneMatch(r -> r instanceof Map<?,?> role && roleName.equals(role.get("name")))) throw new AccessDeniedException("Current IAM administrator role is required");
            return bearer;
        } catch(RestClientException error) {throw unavailable();}
    }
    @Override public void requirePlatformAdministrator(ActorIdentity actor) {requireRole(actor,"justbaf-platform-admin");}
    void requireTenantRole(ActorIdentity actor,String groupId) {
        if(groupId==null) throw new AccessDeniedException("Tenant group binding required");
        String bearer=requireRole(actor,"justbaf-tenant-admin");
        try {
            for(int first=0;first<10000;first+=100) {
                int offset=first;
                List<?> groups=adminClient.get().uri(b -> b.pathSegment("users",actor.subject(),"groups").queryParam("first",offset).queryParam("max",100).build()).headers(h -> h.setBearerAuth(bearer)).retrieve().body(List.class);
                if(groups!=null && groups.stream().anyMatch(g -> g instanceof Map<?,?> group && groupId.equals(group.get("id")))) return;
                if(groups==null || groups.size()<100) break;
            }
            throw new AccessDeniedException("Current tenant-specific group membership required");
        } catch(RestClientException error) {throw unavailable();}
    }
    private ResponseStatusException unavailable() { return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"IAM eligibility could not be verified. No bootstrap command was accepted."); }
}
