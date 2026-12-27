package com.justjava.justbaf.identity.application;
import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;
@ConfigurationProperties("justbaf.identity.provisioner")
public record ProvisioningClientSettings(boolean enabled,String issuer,String clientId,String clientSecret,String applicationClientUuid,boolean allowLoopbackHttp,UUID managedUsersGroupId) {
 @Override public String toString(){return "ProvisioningClientSettings[enabled="+enabled+"]";}
}
