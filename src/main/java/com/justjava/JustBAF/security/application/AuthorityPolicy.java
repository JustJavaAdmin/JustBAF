package com.justjava.justbaf.security.application;

import com.justjava.justbaf.security.api.AuthorityDecision;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Pure policy shared by assignment and the live completion check. */
public final class AuthorityPolicy {
    private AuthorityPolicy() {}

    public static AuthorityDecision evaluate(UUID actor, UUID initiator, BigDecimal amount, String currency,
                                             BigDecimal limit, String grantedCurrency,
                                             Instant validFrom, Instant validTo, Instant now) {
        if (actor == null || initiator == null || now == null || actor.equals(initiator) || amount == null || amount.signum() <= 0
                || limit == null || currency == null || !currency.equals(grantedCurrency)
                || amount.compareTo(limit) > 0 || validFrom == null || now.isBefore(validFrom)
                || (validTo != null && !now.isBefore(validTo))) return AuthorityDecision.DENY;
        return AuthorityDecision.PERMIT;
    }
}
