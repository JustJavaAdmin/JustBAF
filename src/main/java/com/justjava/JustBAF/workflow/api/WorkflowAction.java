package com.justjava.justbaf.workflow.api;
import java.time.Instant;
public record WorkflowAction(String activityId,String actorName,String action,String comments,long objectRevision,Instant occurredAt) {}
