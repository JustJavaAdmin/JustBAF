package com.justjava.justbaf.security.application;

import com.justjava.justbaf.security.api.*;
import com.justjava.justbaf.tenant.api.TenantScope;
import com.justjava.justbaf.evidence.api.BusinessEvidence;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

@Service
@Transactional(propagation=Propagation.MANDATORY)
public class DirectAuthorityService implements AuthorityService {
    private final JdbcTemplate jdbc;
    private final ConfigurationAccess access;
    private final BusinessEvidence evidence;
    public DirectAuthorityService(JdbcTemplate jdbc, ConfigurationAccess access, BusinessEvidence evidence) {
        this.jdbc=jdbc; this.access=access; this.evidence=evidence;
    }
    private static final RowMapper<AuthorityGrant> MAPPER=(r,n) -> new AuthorityGrant(
            r.getObject("id",UUID.class),r.getObject("membership_id",UUID.class),r.getString("display_name"),
            r.getString("action"),r.getBigDecimal("limit_amount"),r.getString("currency"),
            r.getTimestamp("valid_from").toInstant(),r.getTimestamp("valid_to")==null?null:r.getTimestamp("valid_to").toInstant(),
            r.getString("status"),r.getLong("revision"),r.getString("creation_reason"),r.getString("revocation_reason"),
            r.getObject("created_by",UUID.class),r.getObject("revoked_by",UUID.class),r.getTimestamp("revoked_at")==null?null:r.getTimestamp("revoked_at").toInstant(),r.getString("membership_status").equals("ACTIVE"));
    public List<AuthorityGrant> eligible(TenantScope s,UUID initiator,String action,BigDecimal amount,String currency) {
        access.lockActive(s);
        dimensions(action,amount,currency);
        if(initiator==null) throw new IllegalArgumentException("Initiator is required");
        return jdbc.query("""
                select g.*,m.display_name,m.status membership_status from baf_authority_grant g join baf_membership m
                on m.tenant_id=g.tenant_id and m.id=g.membership_id
                where g.tenant_id=? and g.organization_id=? and m.organization_id=? and m.status='ACTIVE'
                and not exists(select 1 from baf_identity_state i where i.issuer=m.issuer and i.subject=m.subject and i.state='DISABLED')
                and g.status='ACTIVE' and g.membership_id<>? and g.action=? and g.currency=?
                and g.limit_amount>=? and g.valid_from<=statement_timestamp()
                and (g.valid_to is null or g.valid_to>statement_timestamp())
                order by g.limit_amount,g.membership_id,g.id
                """,MAPPER,s.tenantId(),s.organizationId(),s.organizationId(),initiator,action,currency,amount);
    }
    public UUID assign(TenantScope s,UUID initiator,String action,BigDecimal amount,String currency) {
        var grants=eligible(s,initiator,action,amount,currency);
        if(grants.isEmpty()) throw new IllegalArgumentException("No independent authorized approver is available");
        var first=grants.getFirst();
        if(grants.stream().anyMatch(g -> !g.membershipId().equals(first.membershipId()) && g.limitAmount().compareTo(first.limitAmount())==0))
            throw new IllegalArgumentException("Multiple equally eligible approvers require an explicit assignment policy");
        return first.membershipId();
    }
    public AuthorityGrant require(TenantScope s,UUID initiator,String action,BigDecimal amount,String currency) {
        return eligible(s,initiator,action,amount,currency).stream().filter(g -> g.membershipId().equals(s.actorId())).findFirst()
                .orElseThrow(() -> new AccessDeniedException("Current authority does not permit this decision"));
    }
    public List<AuthorityGrant> grants(TenantScope s) {
        access.require(s,"authority.manage");
        return jdbc.query("""
                select g.*,m.display_name,m.status membership_status from baf_authority_grant g join baf_membership m
                on m.tenant_id=g.tenant_id and m.id=g.membership_id
                where g.tenant_id=? and g.organization_id=? order by g.valid_from desc,g.id limit 200
                """,MAPPER,s.tenantId(),s.organizationId());
    }
    public List<Member> members(TenantScope s) {
        access.require(s,"authority.manage");
        return jdbc.query("select id,display_name from baf_membership where tenant_id=? and organization_id=? and status='ACTIVE' and id<>? order by display_name,id limit 200",
                (r,n) -> new Member(r.getObject("id",UUID.class),r.getString("display_name")),s.tenantId(),s.organizationId(),s.actorId());
    }
    public AuthorityPage searchGrants(TenantScope s,String query,UUID before) {
        access.require(s,"authority.manage");String pattern=pattern(query);
        var args=new ArrayList<Object>(List.of(s.tenantId(),s.organizationId(),pattern));
        String sql="""
                select g.*,m.display_name,m.status membership_status from baf_authority_grant g join baf_membership m
                on m.tenant_id=g.tenant_id and m.id=g.membership_id where g.tenant_id=? and g.organization_id=?
                and lower(concat_ws(' ',m.display_name,g.action,g.currency,g.status,g.id::text)) like ? escape '!'
                """;
        if(before!=null){sql+=" and g.id<?";args.add(before);}
        var rows=jdbc.query(sql+" order by g.id desc limit 26",MAPPER,args.toArray());boolean more=rows.size()>25;
        var items=more?rows.subList(0,25):rows;return new AuthorityPage(items,more?items.getLast().id():null);
    }
    public List<Member> searchMembers(TenantScope s,String query) {
        access.require(s,"authority.manage");return jdbc.query("""
                select id,display_name from baf_membership where tenant_id=? and organization_id=? and status='ACTIVE' and id<>?
                and lower(concat_ws(' ',display_name,id::text)) like ? escape '!' order by display_name,id limit 200
                """,(r,n)->new Member(r.getObject("id",UUID.class),r.getString("display_name")),s.tenantId(),s.organizationId(),s.actorId(),pattern(query));
    }
    private static String pattern(String query) {
        if(query!=null && query.length()>120) throw new IllegalArgumentException("Search must be at most 120 characters");
        return "%"+(query==null?"":query.strip().toLowerCase(java.util.Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_"))+"%";
    }
    public AuthorityGrant grant(TenantScope s,UUID member,String action,BigDecimal limit,String currency,Instant from,Instant to,String reason) {
        access.require(s,"authority.manage");
        dimensions(action,limit,currency); reason=reason(reason);
        if(member==null || member.equals(s.actorId())) throw new IllegalArgumentException("Choose another active member; self-grants are prohibited");
        if(from==null || (to!=null && (!to.isAfter(from) || !to.isAfter(Instant.now()))))
            throw new IllegalArgumentException("Grant validity must be an ordered, unexpired interval");
        boolean active=Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from baf_membership where tenant_id=? and organization_id=? and id=? and status='ACTIVE')",
                Boolean.class,s.tenantId(),s.organizationId(),member));
        if(!active) throw new IllegalArgumentException("Choose an active member of this organization");
        UUID id=UUID.randomUUID();
        jdbc.update("""
                insert into baf_authority_grant(id,tenant_id,organization_id,membership_id,action,limit_amount,currency,valid_from,valid_to,created_by,creation_reason)
                values (?,?,?,?,?,?,?,?,?,?,?)
                """,id,s.tenantId(),s.organizationId(),member,action,limit,currency,Timestamp.from(from),to==null?null:Timestamp.from(to),s.actorId(),reason);
        evidence.append(s,"AuthorityGranted",id.toString(),"ACTIVE");
        return new AuthorityGrant(id,member,members(s).stream().filter(m -> m.id().equals(member)).map(Member::displayName).findFirst().orElse("Member"),action,limit,currency,from,to,"ACTIVE",0);
    }
    public void revoke(TenantScope s,UUID id,long revision,String reason) {
        access.require(s,"authority.manage"); reason=reason(reason);
        if(revision<0) throw new IllegalArgumentException("Revision must be nonnegative");
        int changed=jdbc.update("""
                update baf_authority_grant set status='REVOKED',revision=revision+1,revoked_by=?,revoked_at=statement_timestamp(),revocation_reason=?
                where tenant_id=? and organization_id=? and id=? and revision=? and status='ACTIVE'
                """,s.actorId(),reason,s.tenantId(),s.organizationId(),id,revision);
        if(changed!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"Grant is unavailable or changed; refresh authority records");
        evidence.append(s,"AuthorityRevoked",id.toString(),"REVOKED");
    }
    static void dimensions(String action,BigDecimal amount,String currency) {
        if(action==null || !action.matches("[a-z][a-z0-9_.-]{1,99}") || currency==null || !currency.matches("[A-Z]{3}")
                || amount==null || amount.signum()<=0 || amount.scale()>4 || amount.precision()-amount.scale()>15)
            throw new IllegalArgumentException("Provide an action, a positive amount of at most 15 integer and 4 decimal digits, and a three-letter uppercase currency");
    }
    static String reason(String value) {
        if(value==null || value.isBlank() || value.strip().length()>1000) throw new IllegalArgumentException("A reason of 1 to 1000 characters is required");
        return value.strip();
    }
}
