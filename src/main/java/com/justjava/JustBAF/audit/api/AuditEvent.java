package com.justjava.justbaf.audit.api;

import java.time.Instant;
import java.util.UUID;

/** Actor name is the current directory label; actorId is the permanent evidence identity. */
public record AuditEvent(UUID id,Instant occurredAt,UUID actorId,String actorName,String action,
                         String resourceId,String outcome,UUID correlationId) {}
