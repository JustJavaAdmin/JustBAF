package com.justjava.justbaf.objects.api;
import java.util.Map;
import java.util.UUID;
public record BusinessObject(UUID id,UUID schemaId,Map<String,Object> data,long revision) {
    public BusinessObject {data=Map.copyOf(data);}
}
