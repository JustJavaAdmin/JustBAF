package com.justjava.justbaf.administration.application;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.util.Set;
@ConfigurationProperties("justbaf.administration.control-plane")
public record ControlPlaneSettings(boolean enabled,String jdbcUrl,String username,String password,
                                   Set<String> acceptedAcr,long maxAuthenticationAgeSeconds) {
    public ControlPlaneSettings {
        acceptedAcr=acceptedAcr==null?Set.of():Set.copyOf(acceptedAcr);
        maxAuthenticationAgeSeconds=maxAuthenticationAgeSeconds==0?300:maxAuthenticationAgeSeconds;
        if (maxAuthenticationAgeSeconds<30 || maxAuthenticationAgeSeconds>900) throw new IllegalArgumentException("Administrative authentication age must be 30-900 seconds");
        if (enabled && (jdbcUrl==null || !jdbcUrl.startsWith("jdbc:postgresql:") || username==null || username.isBlank() || password==null || password.isBlank()
                || acceptedAcr.isEmpty() || acceptedAcr.stream().anyMatch(String::isBlank)))
            throw new IllegalArgumentException("Control plane requires separate PostgreSQL credentials and qualified MFA assurance values");
    }
    @Override public String toString() {return "ControlPlaneSettings[enabled="+enabled+"]";}
}
