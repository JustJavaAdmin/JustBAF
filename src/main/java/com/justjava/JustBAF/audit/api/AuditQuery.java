package com.justjava.justbaf.audit.api;

import java.time.Instant;
import java.util.UUID;

public record AuditQuery(String action,String resourceId,UUID actorId,UUID correlationId,
                         Instant from,Instant until,int limit,String cursor) {
    public AuditQuery {
        action=bounded(action,100,"Action");resourceId=bounded(resourceId,255,"Resource");
        cursor=bounded(cursor,256,"Cursor");
        if(limit<1 || limit>100) throw new IllegalArgumentException("Page size must be between 1 and 100");
        if(from!=null && until!=null && !from.isBefore(until)) throw new IllegalArgumentException("From must be earlier than until");
    }
    private static String bounded(String value,int max,String label) {
        if(value==null || value.isBlank()) return null;
        if(value.length()>max) throw new IllegalArgumentException(label+" exceeds its maximum length");
        return value.strip();
    }
    public static AuditQuery latest() {return new AuditQuery(null,null,null,null,null,null,25,null);}
}
