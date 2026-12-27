package com.justjava.justbaf.identity;

import com.justjava.justbaf.identity.application.*;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class KeycloakEligibilityTest {
    HttpServer server; String issuer; List<String> paths; boolean enabled=true,role=true,fail=false,deleted=false,redirect=false; String returnedId="operator";
    final String appId="99999999-0000-4000-8000-000000000001";
    @BeforeEach void endpoint() throws Exception {
        paths=Collections.synchronizedList(new ArrayList<>());
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        issuer="http://127.0.0.1:"+server.getAddress().getPort()+"/realms/qa";
        server.createContext("/",exchange -> {
            String path=exchange.getRequestURI().getPath();paths.add(path);
            String body;
            if (deleted && path.equals("/admin/realms/qa/users/operator")) {exchange.sendResponseHeaders(404,-1);exchange.close();return;}
            if (redirect) {exchange.getResponseHeaders().add("Location","http://127.0.0.1:"+server.getAddress().getPort()+"/redirected");exchange.sendResponseHeaders(302,-1);exchange.close();return;}
            if (fail) body="{\"error\":\"sensitive-provider-response\"}";
            else if (path.equals("/realms/qa/protocol/openid-connect/token")) body="{\"access_token\":\"test-bearer\"}";
            else if (path.equals("/admin/realms/qa/users/operator")) body="{\"id\":\""+returnedId+"\",\"enabled\":"+enabled+"}";
            else if (path.equals("/admin/realms/qa/users/operator/role-mappings/clients/"+appId+"/composite")) body=role?"[{\"name\":\"justbaf-platform-admin\"}]":"[]";
            else {exchange.sendResponseHeaders(404,-1);exchange.close();return;}
            exchange.getResponseHeaders().add("Content-Type","application/json");byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(fail?503:200,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();
        });server.start();
    }
    @AfterEach void stop() {server.stop(0);}
    KeycloakAdminSettings settings() {return new KeycloakAdminSettings(true,issuer,"service-client","test-secret",appId,true);}
    @Test void verifiesEnabledSubjectAndEffectiveClientRolesAtTrustedPaths() {
        new KeycloakEligibility(settings()).requirePlatformAdministrator(new ActorIdentity(issuer,"operator"));
        assertThat(paths).containsExactly("/realms/qa/protocol/openid-connect/token","/admin/realms/qa/users/operator",
            "/admin/realms/qa/users/operator/role-mappings/clients/"+appId+"/composite");
    }
    @Test void roleRemovalAndDisabledAccountDenyEvenWithOldLogin() {
        var adapter=new KeycloakEligibility(settings());role=false;
        assertThatThrownBy(() -> adapter.requirePlatformAdministrator(new ActorIdentity(issuer,"operator"))).isInstanceOf(AccessDeniedException.class);
        role=true;enabled=false;
        assertThatThrownBy(() -> adapter.requirePlatformAdministrator(new ActorIdentity(issuer,"operator"))).isInstanceOf(AccessDeniedException.class);
    }
    @Test void mismatchingReturnedSubjectIsDenied() {
        returnedId="someone-else";
        assertThatThrownBy(() -> new KeycloakEligibility(settings()).requirePlatformAdministrator(new ActorIdentity(issuer,"operator"))).isInstanceOf(AccessDeniedException.class);
    }
    @Test void outageIs503WithoutProviderBodyOrSecrets() {
        fail=true;
        assertThatThrownBy(() -> new KeycloakEligibility(settings()).requirePlatformAdministrator(new ActorIdentity(issuer,"operator")))
            .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503").hasMessageNotContaining("sensitive-provider-response").hasMessageNotContaining("test-secret");
    }
    @Test void foreignIssuerAndPathSubjectsAreRejectedBeforeRemoteCall() {
        var adapter=new KeycloakEligibility(settings());
        assertThatThrownBy(() -> adapter.requirePlatformAdministrator(new ActorIdentity("https://foreign.invalid","operator"))).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> adapter.requirePlatformAdministrator(new ActorIdentity(issuer,"../other"))).isInstanceOf(AccessDeniedException.class);
        assertThat(paths).isEmpty();
    }
    @Test void deletedAccountDeniesCurrentEligibility() {
        deleted=true;
        assertThatThrownBy(() -> new KeycloakEligibility(settings()).requirePlatformAdministrator(new ActorIdentity(issuer,"operator")))
            .isInstanceOf(AccessDeniedException.class).hasMessageContaining("no longer available");
    }
    @Test void credentialsNeverFollowProviderRedirects() {
        redirect=true;
        assertThatThrownBy(() -> new KeycloakEligibility(settings()).requirePlatformAdministrator(new ActorIdentity(issuer,"operator")))
            .isInstanceOf(ResponseStatusException.class);
        assertThat(paths).containsExactly("/realms/qa/protocol/openid-connect/token");
    }
    @Test void disabledAdapterFailsClosedAndSettingsDoNotPrintCredentials() {
        assertThatThrownBy(() -> new KeycloakEligibility(new KeycloakAdminSettings(false,null,null,null,null,false))
            .requirePlatformAdministrator(new ActorIdentity(issuer,"operator"))).isInstanceOf(ResponseStatusException.class);
        assertThat(settings().toString()).doesNotContain("test-secret");
        assertThatThrownBy(() -> new KeycloakEligibility(new KeycloakAdminSettings(true,issuer,"service-client","test-secret",appId,false)))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
