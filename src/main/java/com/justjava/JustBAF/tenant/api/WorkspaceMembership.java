package com.justjava.justbaf.tenant.api;

import java.util.UUID;

public record WorkspaceMembership(UUID id, UUID tenantId, UUID organizationId,
                                  String tenantName, String organizationName, String displayName) {}
