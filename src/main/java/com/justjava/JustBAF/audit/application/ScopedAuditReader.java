package com.justjava.justbaf.audit.application;

import com.justjava.justbaf.audit.api.*;
import com.justjava.justbaf.security.api.ConfigurationAccess;
import com.justjava.justbaf.tenant.api.TenantScope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

@Service
@Transactional(propagation=Propagation.MANDATORY)
public class ScopedAuditReader implements AuditReader {
    private final JdbcTemplate jdbc;private final ConfigurationAccess permissions;
    public ScopedAuditReader(JdbcTemplate jdbc,ConfigurationAccess permissions) {this.jdbc=jdbc;this.permissions=permissions;}
    public AuditPage search(TenantScope s,AuditQuery q) {
        permissions.require(s,"audit.read");
        if(q==null) throw new IllegalArgumentException("An audit query is required");
        var sql=new StringBuilder("""
                select e.*,coalesce(m.display_name,'Former or unavailable member') actor_name
                from baf_audit_event e left join baf_membership m on m.tenant_id=e.tenant_id
                and m.organization_id=e.organization_id and m.id=e.actor_id
                where e.tenant_id=? and e.organization_id=?
                """);
        var args=new ArrayList<Object>();args.add(s.tenantId());args.add(s.organizationId());
        add(sql,args,"e.action",q.action());add(sql,args,"e.resource_id",q.resourceId());
        add(sql,args,"e.actor_id",q.actorId());add(sql,args,"e.correlation_id",q.correlationId());
        if(q.from()!=null) {sql.append(" and e.occurred_at>=?");args.add(Timestamp.from(q.from()));}
        if(q.until()!=null) {sql.append(" and e.occurred_at<?");args.add(Timestamp.from(q.until()));}
        if(q.cursor()!=null) {
            var cursor=decode(q.cursor());sql.append(" and (e.occurred_at,e.id)<(?,?)");
            args.add(Timestamp.from(cursor.at()));args.add(cursor.id());
        }
        sql.append(" order by e.occurred_at desc,e.id desc limit ?");args.add(q.limit()+1);
        var rows=jdbc.query(sql.toString(),(r,n) -> new AuditEvent(r.getObject("id",UUID.class),r.getTimestamp("occurred_at").toInstant(),
                r.getObject("actor_id",UUID.class),r.getString("actor_name"),r.getString("action"),r.getString("resource_id"),
                r.getString("outcome"),r.getObject("correlation_id",UUID.class)),args.toArray());
        boolean more=rows.size()>q.limit();var events=more?rows.subList(0,q.limit()):rows;
        String next=more?encode(events.getLast()):null;
        return new AuditPage(events,next);
    }
    public AuditOptions options(TenantScope s,String search) {
        permissions.require(s,"audit.read");if(search!=null && search.length()>120) throw new IllegalArgumentException("Member search must be at most 120 characters");
        String pattern="%"+(search==null?"":search.strip().toLowerCase(Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_"))+"%";
        var members=jdbc.query("""
                select id,display_name from baf_membership where tenant_id=? and organization_id=?
                and lower(concat_ws(' ',display_name,id::text)) like ? escape '!' order by display_name,id limit 50
                """,(r,n)->new AuditOptions.Member(r.getObject("id",UUID.class),r.getString("display_name")),s.tenantId(),s.organizationId(),pattern);
        var actions=jdbc.queryForList("select distinct action from baf_audit_event where tenant_id=? and organization_id=? order by action limit 100",String.class,s.tenantId(),s.organizationId());
        return new AuditOptions(members,actions);
    }
    private static void add(StringBuilder sql,List<Object> args,String column,Object value) {
        if(value!=null) {sql.append(" and ").append(column).append("=?");args.add(value);}
    }
    private record Cursor(Instant at,UUID id) {}
    private static Cursor decode(String value) {
        try {
            String text=new String(Base64.getUrlDecoder().decode(value),StandardCharsets.UTF_8);
            var parts=text.split("\\|",-1);
            if(parts.length!=3 || !parts[0].equals("1")) throw new IllegalArgumentException();
            return new Cursor(Instant.parse(parts[1]),UUID.fromString(parts[2]));
        } catch(RuntimeException ex) {throw new IllegalArgumentException("Invalid audit cursor; restart the search");}
    }
    private static String encode(AuditEvent event) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(("1|"+event.occurredAt()+"|"+event.id()).getBytes(StandardCharsets.UTF_8));
    }
}
