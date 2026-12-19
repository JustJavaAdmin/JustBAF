package com.justjava.justbaf.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

class AdministrationAuthoritiesTest {
    private final AdministrationAuthorities mapper=new AdministrationAuthorities();
    private OidcUserAuthority authority(Object roles) {
        return new OidcUserAuthority(new OidcIdToken("test",Instant.now(),Instant.now().plusSeconds(60),
            Map.of("sub","operator","justbaf_roles",roles)));
    }
    @Test void recognizesOnlyExplicitClientRoleNames() {
        assertThat(mapper.mapAuthorities(List.of(authority(List.of("justbaf-tenant-admin","realm-admin","unknown")))))
            .extracting(a -> a.getAuthority()).contains(AdministrationAuthorities.TENANT).doesNotContain(AdministrationAuthorities.PLATFORM,"ROLE_REALM_ADMIN");
    }
    @Test void malformedScalarClaimDoesNotGrantAccess() {
        assertThat(mapper.mapAuthorities(List.of(authority("justbaf-platform-admin"))))
            .extracting(a -> a.getAuthority()).doesNotContain(AdministrationAuthorities.PLATFORM);
    }
    @Test void preservesOrdinaryAuthoritiesButStripsInjectedReservedOnes() {
        assertThat(mapper.mapAuthorities(List.of(new SimpleGrantedAuthority("SCOPE_openid"),new SimpleGrantedAuthority(AdministrationAuthorities.PLATFORM))))
            .extracting(a -> a.getAuthority()).containsExactly("SCOPE_openid");
    }
    @Test void ignoresUserInfoRoleClaim() {
        var token=new OidcIdToken("test",Instant.now(),Instant.now().plusSeconds(60),Map.of("sub","operator"));
        var info=new OidcUserInfo(Map.of("sub","operator","justbaf_roles",List.of("justbaf-platform-admin")));
        assertThat(mapper.mapAuthorities(List.of(new OidcUserAuthority(token,info))))
            .extracting(a -> a.getAuthority()).doesNotContain(AdministrationAuthorities.PLATFORM);
    }
    @Test void mapsBothExplicitRoles() {
        assertThat(mapper.mapAuthorities(List.of(authority(List.of("justbaf-platform-admin","justbaf-tenant-admin")))))
            .extracting(a -> a.getAuthority()).contains(AdministrationAuthorities.PLATFORM,AdministrationAuthorities.TENANT);
    }
}
