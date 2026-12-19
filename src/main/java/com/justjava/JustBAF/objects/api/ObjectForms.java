package com.justjava.justbaf.objects.api;
import com.justjava.justbaf.tenant.api.TenantScope;
import java.util.*;
public interface ObjectForms {
    SchemaVersion registerSchema(TenantScope scope,String key,String title,List<FieldSpec> fields);
    FormVersion registerForm(TenantScope scope,String key,String title,UUID schemaId,List<FormField> fields);
    List<SchemaVersion> schemas(TenantScope scope);
    List<FormVersion> forms(TenantScope scope);
    SchemaVersion schema(TenantScope scope,UUID id);
    FormVersion form(TenantScope scope,UUID id);
    Map<String,Object> validate(TenantScope scope,UUID formId,Map<String,Object> existing,Map<String,Object> submitted);
    BusinessObject create(TenantScope scope,UUID formId,Map<String,Object> submitted);
    BusinessObject get(TenantScope scope,UUID id);
    void share(TenantScope scope,UUID id,UUID participant);
    BusinessObject apply(TenantScope scope,UUID id,UUID formId,long expectedRevision,Map<String,Object> submitted);
}
