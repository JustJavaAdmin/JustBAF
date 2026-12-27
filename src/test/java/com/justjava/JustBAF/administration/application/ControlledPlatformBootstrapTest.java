package com.justjava.justbaf.administration.application;

import com.justjava.justbaf.administration.api.PlatformBootstrap;
import com.justjava.justbaf.identity.api.IamEligibility;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ControlledPlatformBootstrapTest {
    final Instant now=Instant.parse("2026-12-19T12:00:00Z");
    final IamEligibility iam=mock(IamEligibility.class);
    BootstrapSettings settings(boolean enabled) {return new BootstrapSettings(enabled,"jdbc:postgresql://localhost:1/unused","restricted","test-only",Set.of("urn:qualified:mfa"),300);}
    PlatformBootstrap.Principal actor(String acr,Instant at,boolean eligible) {return new PlatformBootstrap.Principal(new ActorIdentity("https://issuer.invalid","subject"),eligible,acr,at);}
    ControlledPlatformBootstrap service(boolean enabled) {return new ControlledPlatformBootstrap(settings(enabled),iam,true,Clock.fixed(now,ZoneOffset.UTC));}
    @Test void disabledSetupDoesNotContactDatabaseOrIam() {
        assertThat(service(false).readiness(actor(null,null,true)).state()).isEqualTo("DISABLED");
        assertThatThrownBy(() -> service(false).consume(actor(null,null,true),UUID.randomUUID())).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(iam);
    }
    @Test void missingWrongExpiredAndFutureAssuranceFailBeforeIamOrDb() {
        for(var actor:List.of(actor(null,now,true),actor("password",now,true),actor("urn:qualified:mfa",now.minusSeconds(300),true),
            actor("urn:qualified:mfa",now.plusSeconds(1),true),actor("urn:qualified:mfa",now,false))) {
            assertThat(service(true).readiness(actor).state()).isEqualTo("RECENT_MFA_REQUIRED");
            assertThatThrownBy(() -> service(true).consume(actor,UUID.randomUUID())).isInstanceOf(AccessDeniedException.class);
        }
        verifyNoInteractions(iam);
    }
    @Test void liveIamDenialPrecedesAnyDatabaseConnection() {
        var actor=actor("urn:qualified:mfa",now,true);
        doThrow(new AccessDeniedException("Current role revoked")).when(iam).requirePlatformAdministrator(actor.identity());
        assertThatThrownBy(() -> service(true).consume(actor,UUID.randomUUID())).isInstanceOf(AccessDeniedException.class).hasMessage("Current role revoked");
        verify(iam).requirePlatformAdministrator(actor.identity());
    }
    @Test void missingCommandNeverContactsIam() {
        assertThatThrownBy(() -> service(true).consume(actor("urn:qualified:mfa",now,true),null)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(iam);
    }
    @Test void invalidSettingsFailClosedAndNeverPrintSecrets() {
        assertThatThrownBy(() -> new BootstrapSettings(true,"jdbc:postgresql://localhost/db","user","sensitive",Set.of(),300)).isInstanceOf(IllegalArgumentException.class);
        assertThat(settings(true).toString()).doesNotContain("test-only","restricted");
    }
}
