package com.justjava.justbaf.identity.application;
import org.springframework.boot.context.properties.ConfigurationProperties;
@ConfigurationProperties("justbaf.identity.invitations")
public record InvitationSettings(boolean enabled,String applicationClientId,String redirectUri) {
 public InvitationSettings {
  if(enabled && (applicationClientId==null || applicationClientId.isBlank() || redirectUri==null ||
    !(redirectUri.startsWith("https://") || redirectUri.startsWith("http://localhost:") || redirectUri.startsWith("http://127.0.0.1:"))))
   throw new IllegalArgumentException("Invitations require the application client ID and trusted HTTPS onboarding redirect");
 }
}
