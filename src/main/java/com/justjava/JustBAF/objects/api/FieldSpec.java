package com.justjava.justbaf.objects.api;
import java.math.BigDecimal;
import java.util.List;
public record FieldSpec(String key,String label,String type,boolean required,Integer maxLength,
                        BigDecimal minimum,BigDecimal maximum,Integer scale,List<String> options) {
    public FieldSpec { options=options==null?List.of():List.copyOf(options); }
}
