package com.justjava.justbaf.tenant.api;

import java.util.UUID;

/** Created only after live membership verification. Never bind this type from a request. */
public record TenantScope(UUID tenantId, UUID organizationId, UUID actorId, UUID correlationId) {}
