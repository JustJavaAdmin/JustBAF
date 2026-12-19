package com.justjava.justbaf.identity.application;
import org.springframework.boot.context.properties.ConfigurationProperties;
@ConfigurationProperties("justbaf.identity.admin")
public record KeycloakAdminSettings(boolean enabled, String issuer, String clientId,
                                    String clientSecret, String applicationClientUuid, boolean allowLoopbackHttp) {
    @Override public String toString() { return "KeycloakAdminSettings[enabled="+enabled+"]"; }
}
