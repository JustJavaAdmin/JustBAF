package com.justjava.justbaf.identity.api;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import java.util.*;
public interface IdentityProvisioner {
 record Candidate(String subject,String name,String email) {}
 record Account(String issuer,String subject,String email,boolean emailVerified,List<String> requiredActions) {}
 record Prepared(String issuer,String subject,String groupId) {}
 default String issuer() {return null;}
 List<Candidate> directory(String email);
 Account account(ActorIdentity actor);
 void requireTenantAdministrator(ActorIdentity actor,String groupId);
 Prepared prepare(UUID operation,UUID tenant,String name,String email,boolean administrator,String selectedSubject);
 void sendInvitation(Prepared identity,boolean administrator);
 void ensureGroup(String subject,String groupId);
 void removeGroup(String subject,String groupId);
}
