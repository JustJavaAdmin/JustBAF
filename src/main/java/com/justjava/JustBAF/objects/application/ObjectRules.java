package com.justjava.justbaf.objects.application;

import com.justjava.justbaf.objects.api.*;
import java.math.*;
import java.time.LocalDate;
import java.util.*;

public final class ObjectRules {
    private static final Set<String> TYPES=Set.of("TEXT","LONG_TEXT","DECIMAL","INTEGER","BOOLEAN","DATE","ENUM");
    private static final Set<String> RESERVED=Set.of("id","tenantId","organizationId","revision","createdBy");
    private ObjectRules() {}
    public static Map<String,Object> normalize(SchemaVersion schema,Map<String,Object> data) {
        var fields=schema.fields().stream().map(f -> new FormField(f.key(),true)).toList();
        return apply(schema,new FormVersion(new UUID(0,0),"internal","Normalization",1,schema.id(),fields),Map.of(),data);
    }
    public static void definition(List<FieldSpec> fields) {
        if(fields==null || fields.isEmpty() || fields.size()>50) fail("A schema needs between 1 and 50 fields");
        var seen=new HashSet<String>();
        for(var f:fields) {
            if(f==null || f.key()==null || !f.key().matches("[a-z][A-Za-z0-9]{0,63}")
                    || f.key().startsWith("baf") || RESERVED.contains(f.key()) || !seen.add(f.key()))
                fail("Field keys must be unique safe business identifiers");
            if(f.label()==null || f.label().isBlank() || f.label().length()>120 || f.type()==null || !TYPES.contains(f.type()))
                fail("Every field needs a label and supported type");
            if(f.maxLength()!=null && (f.maxLength()<1 || f.maxLength()>4000)) fail("Text length must be 1–4000");
            if(f.scale()!=null && (f.scale()<0 || f.scale()>4)) fail("Decimal scale must be 0–4");
            if(f.minimum()!=null && f.maximum()!=null && f.minimum().compareTo(f.maximum())>0) fail("Minimum exceeds maximum");
            if(f.options().size()>100 || new HashSet<>(f.options()).size()!=f.options().size()
                    || f.options().stream().anyMatch(v -> v==null || v.isBlank() || v.length()>120)) fail("Invalid enum choices");
            if(f.type().equals("ENUM") && f.options().isEmpty()) fail("Enum fields need choices");
            if(!f.type().equals("ENUM") && !f.options().isEmpty()) fail("Only enum fields may define choices");
        }
    }
    public static Map<String,Object> apply(SchemaVersion schema,FormVersion form,Map<String,Object> existing,Map<String,Object> submitted) {
        if(existing==null || submitted==null || submitted.size()>50) fail("Provide a bounded object submission");
        var permitted=new HashSet<String>();
        for(var f:form.fields()) if(f.editable()) permitted.add(f.key());
        if(!permitted.containsAll(submitted.keySet())) fail("Hidden or read-only fields cannot be submitted");
        var combined=new LinkedHashMap<String,Object>(existing);
        submitted.forEach((key,value) -> {if(value==null || value instanceof String text && text.isBlank()) combined.remove(key); else combined.put(key,value);});
        var known=new HashSet<String>();
        var normalized=new LinkedHashMap<String,Object>();
        for(var f:schema.fields()) {
            known.add(f.key()); Object value=combined.get(f.key());
            if(value==null) {if(f.required()) fail(f.label()+" is required"); continue;}
            try {normalized.put(f.key(),normalize(f,value));}
            catch(IllegalArgumentException|ArithmeticException ex) {fail(f.label()+": "+ex.getMessage());}
        }
        if(!known.containsAll(combined.keySet())) fail("Unknown object field");
        return Collections.unmodifiableMap(normalized);
    }
    private static Object normalize(FieldSpec f,Object value) {
        return switch(f.type()) {
            case "TEXT","LONG_TEXT","ENUM" -> {
                if(!(value instanceof String)) throw new IllegalArgumentException("must be text");
                String text=((String)value).strip();
                int limit=f.maxLength()==null?(f.type().equals("LONG_TEXT")?4000:500):f.maxLength();
                if(text.length()>limit) throw new IllegalArgumentException("text is too long");
                if(f.type().equals("ENUM") && !f.options().contains(text)) throw new IllegalArgumentException("select an allowed choice");
                yield text;
            }
            case "DECIMAL","INTEGER" -> {
                if(!(value instanceof Number || value instanceof String)) throw new IllegalArgumentException("must be numeric");
                String text=value.toString();
                if(text.length()>64 || !text.matches("-?[0-9]+(?:\\.[0-9]+)?")) throw new IllegalArgumentException("use an ordinary decimal number");
                BigDecimal amount=new BigDecimal(text);
                int scale=f.type().equals("INTEGER")?0:(f.scale()==null?2:f.scale());
                amount=amount.setScale(scale,RoundingMode.UNNECESSARY);
                if(amount.precision()>19) throw new IllegalArgumentException("number exceeds supported precision");
                if(f.minimum()!=null && amount.compareTo(f.minimum())<0 || f.maximum()!=null && amount.compareTo(f.maximum())>0)
                    throw new IllegalArgumentException("outside configured range");
                yield amount;
            }
            case "BOOLEAN" -> {
                if(value instanceof Boolean b) yield b;
                if("true".equals(value)) yield true;
                if("false".equals(value)) yield false;
                throw new IllegalArgumentException("must be true or false");
            }
            case "DATE" -> {
                if(!(value instanceof String text) || text.length()!=10) throw new IllegalArgumentException("use YYYY-MM-DD");
                try {yield LocalDate.parse(text).toString();}
                catch(java.time.DateTimeException ex) {throw new IllegalArgumentException("invalid calendar date");}
            }
            default -> throw new IllegalArgumentException("unsupported field type");
        };
    }
    private static void fail(String message) {throw new IllegalArgumentException(message);}
}
