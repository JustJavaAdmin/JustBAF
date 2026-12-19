package com.justjava.justbaf.commands.application;
import com.justjava.justbaf.commands.api.OnceCommands;
import com.justjava.justbaf.security.api.ConfigurationAccess;
import com.justjava.justbaf.tenant.api.TenantScope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import java.util.function.Supplier;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
@Service
@Transactional(propagation=Propagation.MANDATORY)
public class TransactionalCommands implements OnceCommands {
    private final JdbcTemplate jdbc;private final ConfigurationAccess access;
    public TransactionalCommands(JdbcTemplate jdbc,ConfigurationAccess access) {this.jdbc=jdbc;this.access=access;}
    public String execute(TenantScope s,UUID key,String permission,String operation,String payload,Supplier<String> action) {
        access.require(s,permission);
        if(key==null || operation==null || operation.length()>80 || payload==null || payload.length()>4_000_000) throw new IllegalArgumentException("A bounded command identity and payload are required");
        String hash;
        try {hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException ex) {throw new IllegalStateException(ex);}
        var prior=jdbc.queryForList("select operation,payload_hash,result from baf_command_receipt where tenant_id=? and organization_id=? and actor_id=? and command_key=?",s.tenantId(),s.organizationId(),s.actorId(),key);
        if(!prior.isEmpty()) {
            if(!operation.equals(prior.getFirst().get("operation")) || !hash.equals(prior.getFirst().get("payload_hash"))) throw new ResponseStatusException(HttpStatus.CONFLICT,"This form was already submitted with different information. Open a fresh form before creating another record.");
            return (String)prior.getFirst().get("result");
        }
        String result=action.get();if(result==null || result.length()>512) throw new IllegalStateException("Command result is invalid");
        jdbc.update("insert into baf_command_receipt(tenant_id,organization_id,actor_id,command_key,operation,payload_hash,result) values (?,?,?,?,?,?,?)",s.tenantId(),s.organizationId(),s.actorId(),key,operation,hash,result);
        return result;
    }
}
