package com.justjava.justbaf.web;

import com.justjava.justbaf.objects.api.*;
import com.justjava.justbaf.release.api.*;
import com.justjava.justbaf.tenant.api.TenantScope;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Explicit authoring example. It creates a draft, never approves or publishes it. */
@Component
public class ConfigurationExamples {
    private final ObjectForms objects;private final PackageReleases releases;
    public ConfigurationExamples(ObjectForms objects,PackageReleases releases) {this.objects=objects;this.releases=releases;}
    public UUID createExpenseDraft(TenantScope s) {
        var existing=releases.drafts(s).stream().filter(d -> d.content().key().equals("configured-expense") && d.maker().equals(s.actorId())).findFirst();
        if(existing.isPresent()) return existing.get().id();
        var schema=objects.registerSchema(s,"configured-expense","Configured expense claim",List.of(
                new FieldSpec("purpose","Expense purpose","LONG_TEXT",true,500,null,null,null,List.of()),
                new FieldSpec("amount","Amount (NGN)","DECIMAL",true,null,new BigDecimal("0.01"),new BigDecimal("1000000"),2,List.of()),
                new FieldSpec("currency","Currency","ENUM",true,null,null,null,null,List.of("NGN"))));
        var start=objects.registerForm(s,"configured-expense-start","New expense claim",schema.id(),schema.fields().stream().map(f -> new FormField(f.key(),true)).toList());
        var review=objects.registerForm(s,"configured-expense-review","Review expense",schema.id(),schema.fields().stream().map(f -> new FormField(f.key(),false)).toList());
        String model;
        try {model=new ClassPathResource("reference/managed-expense.bpmn20.xml").getContentAsString(StandardCharsets.UTF_8);}
        catch(java.io.IOException ex) {throw new IllegalStateException("Example model is unavailable",ex);}
        var binding=new UserTaskBinding(review.id(),"AUTHORITY_BASED","expense.approve","amount","currency",List.of("APPROVE","REJECT"),"approved",true);
        return releases.create(s,new ProcessBlueprint("configured-expense","Configured expense approval",model,start.id(),Map.of("approveExpense",binding),Map.of("notifyRequester","notification.enqueue"),Map.of("approvedEnd","APPROVED","rejectedEnd","REJECTED"))).id();
    }
}
