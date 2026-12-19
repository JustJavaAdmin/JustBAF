package com.justjava.justbaf.web;

import com.justjava.justbaf.audit.api.AuditQuery;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

final class AuditParameters {
    private AuditParameters() {}
    static AuditQuery parse(Map<String,String> p) {
        try {
            return new AuditQuery(p.get("action"),p.get("resourceId"),id(p.get("actorId")),id(p.get("correlationId")),
                    at(p.get("from")),at(p.get("until")),blank(p.get("limit"))?25:Integer.parseInt(p.get("limit")),p.get("cursor"));
        } catch(java.time.format.DateTimeParseException ex) {
            throw new IllegalArgumentException("Use full UTC timestamps, for example 2026-12-18T09:00:00Z");
        } catch(NumberFormatException ex) {throw new IllegalArgumentException("Page size must be an integer between 1 and 100");}
    }
    private static UUID id(String v) {
        if(blank(v)) return null;
        try {return UUID.fromString(v);} catch(IllegalArgumentException ex) {throw new IllegalArgumentException("Actor and correlation filters must be valid UUIDs");}
    }
    private static Instant at(String v) {if(blank(v)) return null;try {return Instant.parse(v);} catch(java.time.format.DateTimeParseException ex){return java.time.LocalDateTime.parse(v).toInstant(java.time.ZoneOffset.UTC);}}
    private static boolean blank(String v) {return v==null || v.isBlank();}
}
