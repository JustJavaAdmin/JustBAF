package com.justjava.justbaf.objects.api;
import java.util.List;
import java.util.UUID;
public record FormVersion(UUID id,String key,String title,int version,UUID schemaId,List<FormField> fields) {
    public FormVersion {fields=List.copyOf(fields);}
}
