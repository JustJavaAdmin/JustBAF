package com.justjava.justbaf.objects;

import com.justjava.justbaf.objects.api.*;
import com.justjava.justbaf.objects.application.ObjectRules;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class ObjectRulesTest {
    private final UUID id=UUID.randomUUID();
    private FieldSpec amount() {return new FieldSpec("amount","Amount","DECIMAL",true,null,new BigDecimal("0.01"),null,2,List.of());}
    private SchemaVersion schema() {return new SchemaVersion(id,"claim","Claim",1,List.of(amount()));}
    private FormVersion form(boolean edit) {return new FormVersion(UUID.randomUUID(),"claim","Claim",1,id,List.of(new FormField("amount",edit)));}
    @Test void moneyNormalizationPreservesExactPrecision() {
        var data=ObjectRules.apply(schema(),form(true),Map.of(),Map.of("amount","12345678901234567.89"));
        assertThat(data.get("amount")).isEqualTo(new BigDecimal("12345678901234567.89"));
        assertThatThrownBy(() -> ObjectRules.apply(schema(),form(true),Map.of(),Map.of("amount","1.001"))).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void readOnlyAndUnknownFieldsCannotBePatched() {
        assertThatThrownBy(() -> ObjectRules.apply(schema(),form(false),Map.of("amount",BigDecimal.TEN),Map.of("amount","20"))).hasMessageContaining("read-only");
        assertThatThrownBy(() -> ObjectRules.apply(schema(),form(true),Map.of(),Map.of("tenantId",UUID.randomUUID().toString()))).hasMessageContaining("read-only");
    }
    @Test void requiredRangeAndDateRulesAreServerEnforced() {
        assertThatThrownBy(() -> ObjectRules.apply(schema(),form(true),Map.of(),Map.of())).hasMessageContaining("required");
        assertThatThrownBy(() -> ObjectRules.apply(schema(),form(true),Map.of(),Map.of("amount","0"))).hasMessageContaining("range");
        var date=new FieldSpec("date","Date","DATE",true,null,null,null,null,List.of());
        var schema=new SchemaVersion(id,"date","Date",1,List.of(date));
        var form=new FormVersion(UUID.randomUUID(),"date","Date",1,id,List.of(new FormField("date",true)));
        assertThatThrownBy(() -> ObjectRules.apply(schema,form,Map.of(),Map.of("date","2026-02-30"))).hasMessageContaining("calendar");
    }
    @Test void definitionsRejectSystemFieldsAndDuplicateKeys() {
        assertThatThrownBy(() -> ObjectRules.definition(List.of(new FieldSpec("tenantId","Tenant","TEXT",true,null,null,null,null,List.of())))).hasMessageContaining("business identifiers");
        assertThatThrownBy(() -> ObjectRules.definition(List.of(amount(),amount()))).hasMessageContaining("unique");
    }
    @Test void falseBooleanIsAValueRatherThanMissingInput() {
        var field=new FieldSpec("agreed","Agreed","BOOLEAN",true,null,null,null,null,List.of());
        var schema=new SchemaVersion(id,"boolean","Boolean",1,List.of(field));
        var form=new FormVersion(UUID.randomUUID(),"boolean","Boolean",1,id,List.of(new FormField("agreed",true)));
        assertThat(ObjectRules.apply(schema,form,Map.of(),Map.of("agreed","false"))).containsEntry("agreed",false);
    }
}
