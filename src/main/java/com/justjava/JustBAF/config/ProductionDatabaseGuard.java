package com.justjava.justbaf.config;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
@Profile("prod")
public class ProductionDatabaseGuard {
    @Bean ApplicationRunner rejectPrivilegedRuntimeDatabaseRole(JdbcTemplate jdbc) {
        return args -> {
            Boolean privileged=jdbc.queryForObject("""
                    select r.rolsuper or r.rolbypassrls or r.rolcreaterole or r.rolcreatedb or exists(
                      select 1 from pg_roles control_role where control_role.rolname in ('baf_control_owner','baf_control_executor','baf_identity_worker')
                      and pg_has_role(current_user,control_role.oid,'MEMBER')) or exists(
                      select 1 from pg_class c where pg_has_role(current_user,c.relowner,'MEMBER') and c.relkind='r'
                      and (c.relname like 'baf_%' or lower(c.relname) like 'act_%'))
                    from pg_roles r where r.rolname=current_user
                    """,Boolean.class);
            if (!Boolean.FALSE.equals(privileged))
                throw new IllegalStateException("Production runtime database role must be non-owner, non-superuser and NOBYPASSRLS");
        };
    }
}
