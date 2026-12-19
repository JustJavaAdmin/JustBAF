package com.justjava.justbaf.workflow.api;
import java.time.Instant;
import java.util.UUID;
public record WorkflowSummary(UUID id,String title,int version,Instant createdAt,String outcome,boolean assignedToYou) {}
