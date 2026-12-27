package com.justjava.justbaf.administration.application;

import com.justjava.justbaf.administration.api.*;
import com.justjava.justbaf.identity.api.IamEligibility;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import java.time.Instant;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlatformTenantServiceTest {
    final IamEligibility iam=mock(IamEligibility.class);
    PlatformTenantService service(boolean enabled) {return new PlatformTenantService(new ControlPlaneSettings(enabled,"jdbc:postgresql://localhost:1/unused","restricted","test-only",Set.of("mfa"),300),iam,true);}
    PlatformTenants.Create command(String key,String zone,String currency,String email) {return new PlatformTenants.Create(UUID.randomUUID(),key," Tenant "," main "," Main organization ",zone,currency," Admin ",email," Setup request ");}
    PlatformBootstrap.Principal actor(String acr,Instant at) {return new PlatformBootstrap.Principal(new ActorIdentity("https://issuer.invalid","operator"),true,acr,at);}
    @Test void validationNormalizesStableKeysWithoutConvertingEmailIntoIdentity() {
        var value=service(false).validate(command(" ATLAS ","UTC","ngn"," Admin@example.invalid "));
        assertThat(value.tenantKey()).isEqualTo("atlas");assertThat(value.organizationCode()).isEqualTo("MAIN");
        assertThat(value.currency()).isEqualTo("NGN");assertThat(value.administratorEmail()).isEqualTo("Admin@example.invalid");
        verifyNoInteractions(iam);
    }
    @Test void invalidKeysTimeZonesCurrencyAndEmailNeverContactIamOrDatabase() {
        for(var c:List.of(command("../foreign","UTC","NGN","a@example.invalid"),command("atlas","offset","NGN","a@example.invalid"),
            command("atlas","UTC","ZZZ","a@example.invalid"),command("atlas","UTC","NGN","invalid")))
            assertThatThrownBy(() -> service(true).create(actor("mfa",Instant.now()),c)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(iam);
    }
    @Test void disabledControlPlaneNeverFallsBackToBusinessCredential() {
        assertThat(service(false).enabled()).isFalse();
        assertThatThrownBy(() -> service(false).create(actor("mfa",Instant.now()),command("atlas","UTC","NGN","a@example.invalid"))).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(iam);
    }
    @Test void staleAndMissingAssuranceFailBeforeIamOrDatabase() {
        for(var a:List.of(actor(null,Instant.now()),actor("mfa",Instant.now().minusSeconds(400))))
            assertThatThrownBy(() -> service(true).search(a,null,null,null,null,20)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(iam);
    }
    @Test void invalidPagingAndStatusFailBeforeIam() {
        assertThatThrownBy(() -> service(true).search(actor("mfa",Instant.now()),null,"OTHER",null,null,20)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service(true).search(actor("mfa",Instant.now()),null,null,Instant.now(),null,20)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service(true).search(actor("mfa",Instant.now()),null,null,null,null,51)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(iam);
    }
    @Test void revokedLiveIamRolePrecedesAnyDatabaseConnection() {
        var actor=actor("mfa",Instant.now());doThrow(new AccessDeniedException("Live role revoked")).when(iam).requirePlatformAdministrator(actor.identity());
        assertThatThrownBy(() -> service(true).create(actor,command("atlas","UTC","NGN","a@example.invalid"))).isInstanceOf(AccessDeniedException.class).hasMessage("Live role revoked");
    }
    @Test void settingsCannotLeakCredentialsOrEnableWithoutMfa() {
        assertThat(new ControlPlaneSettings(false,null,null,"secret",null,0).toString()).doesNotContain("secret");
        assertThatThrownBy(() -> new ControlPlaneSettings(true,"jdbc:postgresql://localhost/db","user","secret",Set.of(),300)).isInstanceOf(IllegalArgumentException.class);
    }
}
