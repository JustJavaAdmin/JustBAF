package com.justjava.justbaf.administration.application;

import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.sql.*;
import java.util.List;

/** No bean registration: the business DataSource and its transaction manager are unchanged. */
final class ControlPlaneDatabase {
    private final DriverManagerDataSource datasource;
    private final List<String> functions;
    private final String executor;
    ControlPlaneDatabase(String url,String username,String password,List<String> functions) {
        this(url,username,password,functions,"baf_control_executor");
    }
    ControlPlaneDatabase(String url,String username,String password,List<String> functions,String executor) {
        if(!List.of("baf_control_executor","baf_identity_worker").contains(executor)) throw new IllegalArgumentException("Unknown executor");this.executor=executor;
        datasource=new DriverManagerDataSource(url,username,password);this.functions=List.copyOf(functions);
        var properties=new java.util.Properties();properties.setProperty("connectTimeout","5");properties.setProperty("socketTimeout","15");datasource.setConnectionProperties(properties);
    }
    Connection open() throws SQLException {
        Connection c=datasource.getConnection();
        try {
            try(var sql=c.createStatement();var rows=sql.executeQuery("""
                select not r.rolsuper and not r.rolbypassrls and not r.rolcreatedb and not r.rolcreaterole
                  and pg_has_role(current_user,'__EXECUTOR__','MEMBER')
                  and not pg_has_role(current_user,'baf_control_owner','MEMBER')
                  and not exists(select 1 from pg_roles other where other.rolname in ('baf_control_executor','baf_identity_worker')
                    and other.rolname<>'__EXECUTOR__' and pg_has_role(current_user,other.oid,'MEMBER'))
                  and not exists(select 1 from pg_roles dangerous where (dangerous.rolsuper or dangerous.rolbypassrls or dangerous.rolcreatedb or dangerous.rolcreaterole)
                    and pg_has_role(current_user,dangerous.oid,'MEMBER'))
                  and not exists(select 1 from pg_roles ordinary where ordinary.rolname='baf_runtime' and pg_has_role(current_user,ordinary.oid,'MEMBER'))
                  and not has_schema_privilege(current_user,'public','CREATE')
                  and not exists(select 1 from pg_class c join pg_namespace n on n.oid=c.relnamespace
                    where n.nspname='public' and c.relkind in ('r','p') and (c.relname like 'baf_%' or lower(c.relname) like 'act_%')
                    and has_table_privilege(current_user,c.oid,'SELECT,INSERT,UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER'))
                from pg_roles r where r.rolname=current_user
                """.replace("__EXECUTOR__",executor))) {
                if (!rows.next() || !rows.getBoolean(1)) throw new SQLException("Unsafe control-plane credential","08004");
            }
            for(String function:functions) {
                try(var sql=c.prepareStatement("select has_function_privilege(current_user,?,'EXECUTE')")) {
                    sql.setString(1,function);try(var rows=sql.executeQuery()) {
                        if (!rows.next() || !rows.getBoolean(1)) throw new SQLException("Missing control function privilege","08004");
                    }
                }
            }
            return c;
        } catch(SQLException error) {c.close();throw error;}
    }
    static void begin(Connection c) throws SQLException {
        c.setAutoCommit(false);
        try(var limits=c.createStatement()) {limits.execute("set local lock_timeout='5s'");limits.execute("set local statement_timeout='10s'");}
    }
}
