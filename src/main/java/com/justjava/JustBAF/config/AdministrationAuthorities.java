package com.justjava.justbaf.config;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Only the explicitly configured ID-token mapper can establish IAM eligibility. */
public final class AdministrationAuthorities implements GrantedAuthoritiesMapper {
    public static final String PLATFORM="ROLE_JUSTBAF_PLATFORM_ADMIN";
    public static final String TENANT="ROLE_JUSTBAF_TENANT_ADMIN";
    @Override public Collection<? extends GrantedAuthority> mapAuthorities(Collection<? extends GrantedAuthority> authorities) {
        var mapped=new HashSet<GrantedAuthority>();
        // Reserved authorities must never survive from an unrelated upstream mapper.
        for (var authority:authorities) {
            if (!Set.of(PLATFORM,TENANT).contains(authority.getAuthority())) mapped.add(authority);
            if (authority instanceof OidcUserAuthority oidc) {
                Object claim=oidc.getIdToken().getClaims().get("justbaf_roles");
                if (claim instanceof Collection<?> roles) {
                    if (roles.contains("justbaf-platform-admin")) mapped.add(new SimpleGrantedAuthority(PLATFORM));
                    if (roles.contains("justbaf-tenant-admin")) mapped.add(new SimpleGrantedAuthority(TENANT));
                }
            }
        }
        return Set.copyOf(mapped);
    }
}
