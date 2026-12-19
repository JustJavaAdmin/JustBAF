package com.justjava.justbaf.security.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AuthorityGrant(UUID id, UUID membershipId, String memberName, String action,
                             BigDecimal limitAmount, String currency, Instant validFrom,
                             Instant validTo, String status, long revision,String creationReason,String revocationReason,
                             UUID createdBy,UUID revokedBy,Instant revokedAt,boolean holderActive) {
    public AuthorityGrant(UUID id,UUID membershipId,String memberName,String action,BigDecimal limitAmount,String currency,Instant validFrom,Instant validTo,String status,long revision) {
        this(id,membershipId,memberName,action,limitAmount,currency,validFrom,validTo,status,revision,null,null,null,null,null,true);
    }
    public String effectiveStatus() {
        if(!status.equals("ACTIVE")) return "Revoked";
        if(!holderActive) return "Holder inactive";
        var now=Instant.now();if(now.isBefore(validFrom)) return "Scheduled";
        if(validTo!=null && !now.isBefore(validTo)) return "Expired";return "Currently effective";
    }
}
