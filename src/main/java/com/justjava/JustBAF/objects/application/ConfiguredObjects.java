package com.justjava.justbaf.objects.application;

import com.justjava.justbaf.objects.api.*;
import com.justjava.justbaf.security.api.ConfigurationAccess;
import com.justjava.justbaf.evidence.api.BusinessEvidence;
import com.justjava.justbaf.tenant.api.TenantScope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.core.type.TypeReference;
import java.util.*;

@Service
@Transactional(propagation=Propagation.MANDATORY)
public class ConfiguredObjects implements ObjectForms {
    private final JdbcTemplate jdbc;
    private final ConfigurationAccess access;
    private final BusinessEvidence evidence;
    private final JsonMapper json=JsonMapper.builder().enable(tools.jackson.databind.DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    public ConfiguredObjects(JdbcTemplate jdbc,ConfigurationAccess access,BusinessEvidence evidence) {
        this.jdbc=jdbc;this.access=access;this.evidence=evidence;
    }
    public SchemaVersion registerSchema(TenantScope s,String key,String title,List<FieldSpec> fields) {
        access.require(s,"configuration.write"); identity(key,title); ObjectRules.definition(fields);
        int version=jdbc.queryForObject("select coalesce(max(version),0)+1 from baf_object_schema where tenant_id=? and organization_id=? and schema_key=?",
                Integer.class,s.tenantId(),s.organizationId(),key);
        var schema=new SchemaVersion(UUID.randomUUID(),key,title.strip(),version,fields);
        jdbc.update("insert into baf_object_schema(id,tenant_id,organization_id,schema_key,title,version,definition,created_by) values (?,?,?,?,?,?,cast(? as jsonb),?)",
                schema.id(),s.tenantId(),s.organizationId(),key,schema.title(),version,json.writeValueAsString(fields),s.actorId());
        evidence.append(s,"SchemaRegistered",schema.id().toString(),"IMMUTABLE"); return schema;
    }
    public FormVersion registerForm(TenantScope s,String key,String title,UUID schemaId,List<FormField> fields) {
        access.require(s,"configuration.write"); identity(key,title); var schema=schema(s,schemaId);
        if(fields==null || fields.isEmpty() || fields.size()>50) throw new IllegalArgumentException("A form needs 1–50 fields");
        var available=new HashSet<String>(); schema.fields().forEach(f -> available.add(f.key()));
        var seen=new HashSet<String>();
        for(var f:fields) if(f==null || !available.contains(f.key()) || !seen.add(f.key())) throw new IllegalArgumentException("Form fields must be unique schema paths");
        int version=jdbc.queryForObject("select coalesce(max(version),0)+1 from baf_form_version where tenant_id=? and organization_id=? and form_key=?",
                Integer.class,s.tenantId(),s.organizationId(),key);
        var form=new FormVersion(UUID.randomUUID(),key,title.strip(),version,schemaId,fields);
        jdbc.update("insert into baf_form_version(id,tenant_id,organization_id,form_key,title,version,schema_id,definition,created_by) values (?,?,?,?,?,?,?,cast(? as jsonb),?)",
                form.id(),s.tenantId(),s.organizationId(),key,form.title(),version,schemaId,json.writeValueAsString(fields),s.actorId());
        evidence.append(s,"FormRegistered",form.id().toString(),"IMMUTABLE"); return form;
    }
    public List<SchemaVersion> schemas(TenantScope s) {
        return jdbc.query("select id from baf_object_schema where tenant_id=? and organization_id=? order by title,version desc limit 200",
                (rs,n) -> schema(s,rs.getObject(1,UUID.class)),s.tenantId(),s.organizationId());
    }
    public List<FormVersion> forms(TenantScope s) {
        return jdbc.query("select id from baf_form_version where tenant_id=? and organization_id=? order by title,version desc limit 200",
                (rs,n) -> form(s,rs.getObject(1,UUID.class)),s.tenantId(),s.organizationId());
    }
    public SchemaVersion schema(TenantScope s,UUID id) {
        var rows=jdbc.query("select * from baf_object_schema where tenant_id=? and organization_id=? and id=?",
                (rs,n) -> new SchemaVersion(id,rs.getString("schema_key"),rs.getString("title"),rs.getInt("version"),
                        json.readValue(rs.getString("definition"),new TypeReference<List<FieldSpec>>() {})),s.tenantId(),s.organizationId(),id);
        return one(rows);
    }
    public FormVersion form(TenantScope s,UUID id) {
        var rows=jdbc.query("select * from baf_form_version where tenant_id=? and organization_id=? and id=?",
                (rs,n) -> new FormVersion(id,rs.getString("form_key"),rs.getString("title"),rs.getInt("version"),rs.getObject("schema_id",UUID.class),
                        json.readValue(rs.getString("definition"),new TypeReference<List<FormField>>() {})),s.tenantId(),s.organizationId(),id);
        return one(rows);
    }
    public Map<String,Object> validate(TenantScope s,UUID formId,Map<String,Object> existing,Map<String,Object> submitted) {
        var form=form(s,formId); return ObjectRules.apply(schema(s,form.schemaId()),form,existing,submitted);
    }
    public BusinessObject create(TenantScope s,UUID formId,Map<String,Object> submitted) {
        access.lockActive(s); var form=form(s,formId); var data=validate(s,formId,Map.of(),submitted);
        UUID id=UUID.randomUUID();
        jdbc.update("insert into baf_business_object(id,tenant_id,organization_id,schema_id,data,created_by) values (?,?,?,?,cast(? as jsonb),?)",
                id,s.tenantId(),s.organizationId(),form.schemaId(),json.writeValueAsString(data),s.actorId());
        snapshot(s,id,0,data); return new BusinessObject(id,form.schemaId(),data,0);
    }
    public BusinessObject get(TenantScope s,UUID id) {
        var rows=jdbc.query("""
                select b.* from baf_business_object b where b.tenant_id=? and b.organization_id=? and b.id=?
                and (b.created_by=? or exists(select 1 from baf_object_participant p
                where p.tenant_id=b.tenant_id and p.object_id=b.id and p.membership_id=?))
                """,(rs,n) -> new BusinessObject(id,rs.getObject("schema_id",UUID.class),
                ObjectRules.normalize(schema(s,rs.getObject("schema_id",UUID.class)),json.readValue(rs.getString("data"),new TypeReference<Map<String,Object>>() {})),rs.getLong("revision")),
                s.tenantId(),s.organizationId(),id,s.actorId(),s.actorId());
        return one(rows);
    }
    public void share(TenantScope s,UUID id,UUID participant) {
        // Internal owner-scoped grant used by trusted workflow callbacks, even if an initiator has left.
        // Browser entry points must always resolve active membership before invoking application services.
        jdbc.queryForObject("select revision from baf_authorization_guard where tenant_id=? for update",Long.class,s.tenantId());
        Boolean valid=jdbc.queryForObject("""
                select exists(select 1 from baf_business_object b join baf_membership m on m.tenant_id=b.tenant_id
                and m.organization_id=b.organization_id join baf_tenant t on t.id=b.tenant_id
                where b.tenant_id=? and b.id=? and b.created_by=? and t.status='ACTIVE'
                and m.id=? and m.status='ACTIVE')
                """,Boolean.class,s.tenantId(),id,s.actorId(),participant);
        if(!Boolean.TRUE.equals(valid)) throw new org.springframework.security.access.AccessDeniedException("Object sharing is not authorized");
        jdbc.update("insert into baf_object_participant(tenant_id,object_id,membership_id) values (?,?,?) on conflict do nothing",s.tenantId(),id,participant);
    }
    public BusinessObject apply(TenantScope s,UUID id,UUID formId,long expectedRevision,Map<String,Object> submitted) {
        access.lockActive(s); var old=get(s,id); var form=form(s,formId);
        if(!old.schemaId().equals(form.schemaId())) throw new IllegalArgumentException("Form and object schema versions differ");
        if(old.revision()!=expectedRevision) throw new ResponseStatusException(HttpStatus.CONFLICT,"Object revision is stale");
        var data=validate(s,formId,old.data(),submitted);
        if(data.equals(old.data())) return old;
        int changed=jdbc.update("update baf_business_object set data=cast(? as jsonb),revision=revision+1 where tenant_id=? and id=? and revision=?",
                json.writeValueAsString(data),s.tenantId(),id,expectedRevision);
        if(changed!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"Object revision is stale");
        snapshot(s,id,expectedRevision+1,data); evidence.append(s,"ObjectUpdated",id.toString(),"UPDATED");
        return new BusinessObject(id,old.schemaId(),data,expectedRevision+1);
    }
    private void snapshot(TenantScope s,UUID id,long revision,Map<String,Object> data) {
        jdbc.update("insert into baf_object_revision(tenant_id,object_id,revision,data,actor_id) values (?,?,?,cast(? as jsonb),?)",
                s.tenantId(),id,revision,json.writeValueAsString(data),s.actorId());
    }
    private static void identity(String key,String title) {
        if(key==null || !key.matches("[a-z][a-z0-9-]{0,79}") || title==null || title.isBlank() || title.length()>160)
            throw new IllegalArgumentException("Provide a stable key and title (up to 160 characters)");
    }
    private static <T> T one(List<T> rows) {
        if(rows.size()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Resource unavailable"); return rows.getFirst();
    }
}
