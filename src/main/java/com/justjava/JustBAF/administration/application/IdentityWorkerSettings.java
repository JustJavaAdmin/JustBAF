package com.justjava.justbaf.administration.application;
import org.springframework.boot.context.properties.ConfigurationProperties;
@ConfigurationProperties("justbaf.identity.worker")
public record IdentityWorkerSettings(boolean enabled,String jdbcUrl,String username,String password) {
 public IdentityWorkerSettings {if(enabled&&(jdbcUrl==null||!jdbcUrl.startsWith("jdbc:postgresql:")||username==null||username.isBlank()||password==null||password.isBlank())) throw new IllegalArgumentException("Identity worker requires a separate restricted PostgreSQL credential");}
 @Override public String toString() {return "IdentityWorkerSettings[enabled="+enabled+"]";}
}
