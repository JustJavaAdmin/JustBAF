package com.justjava.justbaf.security.application;

import com.justjava.justbaf.security.api.SecurityDenials;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
public class SecurityDenialRecorder implements SecurityDenials {
    private final JdbcTemplate jdbc;
    public SecurityDenialRecorder(JdbcTemplate jdbc) {this.jdbc=jdbc;}

    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void record(String issuer,String subject,String route,UUID correlationId) {
        jdbc.update("insert into baf_security_denial(id,issuer,subject,route,correlation_id) values (?,?,?,?,?)",
                UUID.randomUUID(),issuer,subject,route.substring(0,Math.min(500,route.length())),correlationId);
    }
}
