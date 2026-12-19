package com.justjava.justbaf.tenant.api;

import java.util.Objects;

public record ActorIdentity(String issuer, String subject) {
    public ActorIdentity {
        Objects.requireNonNull(issuer);
        Objects.requireNonNull(subject);
        if (issuer.isBlank() || subject.isBlank()) throw new IllegalArgumentException("Identity is required");
    }
}
