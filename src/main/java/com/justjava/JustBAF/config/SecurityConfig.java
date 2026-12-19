package com.justjava.justbaf.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.oidc.web.logout.OidcClientInitiatedLogoutSuccessHandler;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            ClientRegistrationRepository clients) throws Exception {

        OidcClientInitiatedLogoutSuccessHandler logoutHandler =
                new OidcClientInitiatedLogoutSuccessHandler(clients);
        logoutHandler.setPostLogoutRedirectUri("{baseUrl}/");

        var resolver = new DefaultOAuth2AuthorizationRequestResolver(clients, "/oauth2/authorization");
        resolver.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce());

        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/error", "/session/help", "/css/**", "/js/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2Login(oauth -> oauth
                        .authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(resolver))
                        .userInfoEndpoint(info -> info.userAuthoritiesMapper(new AdministrationAuthorities()))
                        .loginPage("/oauth2/authorization/keycloak")
                        .successHandler((request,response,authentication) -> {
                            var cache=new org.springframework.security.web.savedrequest.HttpSessionRequestCache();
                            var saved=cache.getRequest(request,response);
                            if(saved!=null && "GET".equals(saved.getMethod())) {
                                var uri=java.net.URI.create(saved.getRedirectUrl());String path=uri.getRawPath();
                                if(path!=null && (path.startsWith("/workspace/") || path.startsWith("/admin/")) && !path.contains("\\"))
                                    request.getSession().setAttribute("returnTo",path+(uri.getRawQuery()==null?"":"?"+uri.getRawQuery()));
                            }
                            cache.removeRequest(request,response);response.sendRedirect(request.getContextPath()+"/dashboard");
                        }))
                .exceptionHandling(errors -> errors.accessDeniedHandler((request,response,error) -> {
                    if(java.util.Optional.ofNullable(request.getHeader("Accept")).orElse("").contains("text/html")) response.sendRedirect(request.getContextPath()+"/session/help");
                    else response.sendError(403);
                }))
                .logout(logout -> logout
                        .logoutSuccessHandler(logoutHandler))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; object-src 'none'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'")));

        return http.build();
    }
}
