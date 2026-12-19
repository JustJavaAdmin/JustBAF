package com.justjava.justbaf.audit.api;
import java.util.*;
public record AuditOptions(List<Member> members,List<String> actions) {
    public record Member(UUID id,String name) {}
    public AuditOptions {members=List.copyOf(members);actions=List.copyOf(actions);}
}
