package com.justjava.justbaf.security;

import com.justjava.justbaf.security.application.AuthorityPolicy;
import com.justjava.justbaf.security.api.AuthorityDecision;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

class AuthorityPolicyTest {
    private final UUID requester=UUID.randomUUID(), approver=UUID.randomUUID();
    private final Instant now=Instant.parse("2026-12-18T10:00:00Z");
    @Test void thresholdEqualityIsPermitted() {
        assertThat(AuthorityPolicy.evaluate(approver,requester,new BigDecimal("100000.00"),"NGN",new BigDecimal("100000"),
                "NGN",now.minusSeconds(1),null,now)).isEqualTo(AuthorityDecision.PERMIT);
    }
    @Test void selfApprovalIsDeniedRegardlessOfLimit() {
        assertThat(AuthorityPolicy.evaluate(requester,requester,BigDecimal.ONE,"NGN",BigDecimal.TEN,"NGN",now,null,now))
                .isEqualTo(AuthorityDecision.DENY);
    }
    @Test void expiryIsExclusiveAndWrongCurrencyIsDenied() {
        assertThat(AuthorityPolicy.evaluate(approver,requester,BigDecimal.ONE,"NGN",BigDecimal.TEN,"NGN",now.minusSeconds(1),now,now))
                .isEqualTo(AuthorityDecision.DENY);
        assertThat(AuthorityPolicy.evaluate(approver,requester,BigDecimal.ONE,"USD",BigDecimal.TEN,"NGN",now,null,now))
                .isEqualTo(AuthorityDecision.DENY);
    }
    @Test void excessAmountIsDenied() {
        assertThat(AuthorityPolicy.evaluate(approver,requester,new BigDecimal("100000.01"),"NGN",new BigDecimal("100000"),
                "NGN",now,null,now)).isEqualTo(AuthorityDecision.DENY);
    }
    @Test void missingInitiatorCannotObtainPermission() {
        assertThat(AuthorityPolicy.evaluate(approver,null,BigDecimal.ONE,"NGN",BigDecimal.TEN,"NGN",now,null,now))
                .isEqualTo(AuthorityDecision.DENY);
    }
}
