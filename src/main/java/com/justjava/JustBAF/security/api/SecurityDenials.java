package com.justjava.justbaf.security.api;
public interface SecurityDenials {
    void record(String issuer,String subject,String route,java.util.UUID correlationId);
}
