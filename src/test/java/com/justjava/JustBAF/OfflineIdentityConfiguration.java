package com.justjava.justbaf;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

@TestConfiguration(proxyBeanMethods=false)
public class OfflineIdentityConfiguration {
    @Bean ClientRegistrationRepository clientRegistrationRepository() {
        return new InMemoryClientRegistrationRepository(ClientRegistration.withRegistrationId("keycloak")
                .clientId("test-client").clientSecret("test-only").authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}").scope("openid","profile")
                .authorizationUri("https://identity.example.invalid/authorize")
                .providerConfigurationMetadata(java.util.Map.of("end_session_endpoint","https://identity.example.invalid/logout"))
                .tokenUri("https://identity.example.invalid/token").jwkSetUri("https://identity.example.invalid/jwks")
                .issuerUri("https://identity.example.invalid").userNameAttributeName("sub").build());
    }
}
