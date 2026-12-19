package com.justjava.justbaf.objects.api;
import java.util.List;
import java.util.UUID;
public record SchemaVersion(UUID id,String key,String title,int version,List<FieldSpec> fields) {
    public SchemaVersion {fields=List.copyOf(fields);}
}
