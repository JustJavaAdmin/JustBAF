package com.justjava.justbaf.expense.application;

import com.justjava.justbaf.evidence.api.BusinessEvidence;
import com.justjava.justbaf.security.api.AuthorityService;
import com.justjava.justbaf.expense.api.*;
import com.justjava.justbaf.tenant.api.TenantScope;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** First reference slice. All calls require a TenantAccess transaction, never a browser-built scope. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ExpenseService implements ExpenseOperations {
    private final JdbcTemplate jdbc;
    private final RuntimeService runtime;
    private final TaskService tasks;
    private final BusinessEvidence evidence;
    private final AuthorityService authority;
    private final JsonMapper json = JsonMapper.builder().build();

    public ExpenseService(JdbcTemplate jdbc, RuntimeService runtime, TaskService tasks, BusinessEvidence evidence, AuthorityService authority) {
        this.jdbc=jdbc; this.runtime=runtime; this.tasks=tasks; this.evidence=evidence;
        this.authority=authority;
    }

    public boolean available(TenantScope scope) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from baf_active_release a join baf_process_release r
                on r.tenant_id=a.tenant_id and r.id=a.release_id
                where a.tenant_id=? and a.package_key='expense-approval' and r.status='PUBLISHED')
                """, Boolean.class, scope.tenantId()));
    }

    public List<ExpenseRequest> requests(TenantScope scope) {
        return jdbc.query("""
                select * from baf_request where tenant_id=? and organization_id=?
                and (initiator_id=? or approver_id=?) order by created_at desc,id limit 100
                """, (rs,row) -> new ExpenseRequest(rs.getObject("id",UUID.class), rs.getString("purpose"),
                rs.getBigDecimal("amount"),rs.getString("currency"),rs.getString("outcome"),rs.getLong("revision"),
                null,false,rs.getTimestamp("created_at").toInstant()), scope.tenantId(),scope.organizationId(),
                scope.actorId(),scope.actorId());
    }

    public ExpenseRequest request(TenantScope scope, UUID requestId) {
        var records = jdbc.query("""
                select * from baf_request where tenant_id=? and organization_id=? and id=?
                and (initiator_id=? or approver_id=?)
                """, (rs,row) -> {
            var task = tasks.createTaskQuery().taskTenantId(scope.tenantId().toString())
                    .processInstanceId(rs.getString("process_instance_id")).singleResult();
            boolean actionable = task != null && scope.actorId().toString().equals(task.getAssignee())
                    && scope.actorId().equals(rs.getObject("approver_id",UUID.class));
            return new ExpenseRequest(rs.getObject("id",UUID.class),rs.getString("purpose"),rs.getBigDecimal("amount"),
                    rs.getString("currency"),rs.getString("outcome"),rs.getLong("revision"),
                    task == null ? null : task.getId(),actionable,rs.getTimestamp("created_at").toInstant());
        },scope.tenantId(),scope.organizationId(),requestId,scope.actorId(),scope.actorId());
        if (records.size()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Request unavailable");
        return records.getFirst();
    }

    public UUID start(TenantScope scope, StartExpense command) {
        if (command.purpose()==null || command.purpose().isBlank() || command.purpose().length()>500
                || command.amount()==null || command.amount().signum()<=0
                || command.amount().compareTo(new java.math.BigDecimal("99999999999999999.99"))>0
                || command.amount().scale()>2 || command.idempotencyKey()==null)
            throw new IllegalArgumentException("Provide a purpose and a positive amount with at most two decimal places");
        guard(scope);
        String purpose=command.purpose().strip();
        var amount=command.amount().setScale(2, RoundingMode.UNNECESSARY);
        String hash=hash(purpose+"\n"+amount.toPlainString());
        var prior=jdbc.queryForList("""
                select id,request_hash from baf_request where tenant_id=? and initiator_id=? and idempotency_key=?
                """,scope.tenantId(),scope.actorId(),command.idempotencyKey());
        if (!prior.isEmpty()) {
            if (!hash.equals(prior.getFirst().get("request_hash"))) conflict("Idempotency key was used for different data");
            return (UUID)prior.getFirst().get("id");
        }
        var releases=jdbc.queryForList("""
                select r.id,r.definition_id from baf_active_release a join baf_process_release r
                on r.tenant_id=a.tenant_id and r.id=a.release_id
                where a.tenant_id=? and a.package_key='expense-approval' and r.status='PUBLISHED'
                """,scope.tenantId());
        if (releases.size()!=1) throw new IllegalArgumentException("Expense approval is not published for this workspace");
        UUID approver=authority.assign(scope,scope.actorId(),"expense.approve",amount,"NGN");
        // Deterministic minimum sufficient authority; no arbitrary administrator fallback.
        UUID id=UUID.randomUUID();
        jdbc.update("""
                insert into baf_request(id,tenant_id,organization_id,release_id,initiator_id,approver_id,
                purpose,amount,currency,data,outcome,idempotency_key,request_hash)
                values (?,?,?,?,?,?,?,?,'NGN',cast(? as jsonb),'PENDING',?,?)
                """,id,scope.tenantId(),scope.organizationId(),releases.getFirst().get("id"),scope.actorId(),approver,
                purpose,amount,json.writeValueAsString(Map.of("purpose",purpose,"amount",amount,"currency","NGN")),
                command.idempotencyKey(),hash);
        var instance=runtime.startProcessInstanceById((String)releases.getFirst().get("definition_id"),id.toString(),
                Map.of("tenantId",scope.tenantId().toString(),"organizationId",scope.organizationId().toString(),
                        "requestId",id.toString(),"initiatorId",scope.actorId().toString()));
        if (!scope.tenantId().toString().equals(instance.getTenantId())) throw new IllegalStateException("Deployment tenant mismatch");
        var task=tasks.createTaskQuery().processInstanceId(instance.getId()).taskTenantId(scope.tenantId().toString()).singleResult();
        if (task==null || !"approveExpense".equals(task.getTaskDefinitionKey())) throw new IllegalStateException("Reference binding mismatch");
        tasks.setAssignee(task.getId(),approver.toString());
        jdbc.update("update baf_request set process_instance_id=? where tenant_id=? and id=?",instance.getId(),scope.tenantId(),id);
        evidence.append(scope,"ProcessStarted",id.toString(),"PENDING");
        evidence.enqueue(scope,"ProcessStarted",id.toString());
        return id;
    }

    public void complete(TenantScope scope, UUID requestId, CompleteExpense command) {
        if (!Set.of("APPROVE","REJECT").contains(Objects.requireNonNullElse(command.action(),""))
                || command.idempotencyKey()==null || command.expectedRevision()<0)
            throw new IllegalArgumentException("Select a supported decision");
        String comments=Objects.requireNonNullElse(command.comments(),"").strip();
        if (comments.length()>2000 || (command.action().equals("REJECT") && comments.isBlank()))
            throw new IllegalArgumentException("A rejection reason is required; comments must be at most 2,000 characters");
        guard(scope);
        String hash=hash(requestId+"\n"+command.action()+"\n"+comments+"\n"+command.expectedRevision());
        var prior=jdbc.queryForList("select request_id,request_hash from baf_task_action where tenant_id=? and actor_id=? and idempotency_key=?",
                scope.tenantId(),scope.actorId(),command.idempotencyKey());
        if (!prior.isEmpty()) {
            if (!hash.equals(prior.getFirst().get("request_hash"))) conflict("Idempotency key was used for a different decision");
            // Recheck current visibility/authority even on a replay.
            request(scope,requestId);
            checkAuthority(scope,requestId);
            return;
        }
        ExpenseRequest request=request(scope,requestId);
        if (request.revision()!=command.expectedRevision() || !"PENDING".equals(request.outcome()))
            conflict("This request has changed. Reload it before deciding.");
        if (!request.actionable()) throw new AccessDeniedException("Task is not assigned to this actor");
        checkAuthority(scope,requestId);
        jdbc.update("""
                insert into baf_task_action(id,tenant_id,request_id,task_id,actor_id,action,comments,idempotency_key,request_hash)
                values (?,?,?,?,?,?,?,?,?)
                """,UUID.randomUUID(),scope.tenantId(),requestId,request.taskId(),scope.actorId(),command.action(),
                comments,command.idempotencyKey(),hash);
        int changed=jdbc.update("update baf_request set outcome=?,revision=revision+1 where tenant_id=? and id=? and revision=? and outcome='PENDING'",
                command.action().equals("APPROVE")?"APPROVED":"REJECTED",scope.tenantId(),requestId,command.expectedRevision());
        if(changed!=1) conflict("This request has already changed");
        tasks.complete(request.taskId(),Map.of("approved",command.action().equals("APPROVE")));
        evidence.append(scope,"TaskCompleted",requestId.toString(),command.action());
        evidence.enqueue(scope,"TaskCompleted",requestId.toString());
    }

    private void guard(TenantScope scope) {
        jdbc.queryForObject("select revision from baf_authorization_guard where tenant_id=? for update",Long.class,scope.tenantId());
        // Locking the guard precedes a fresh membership check, closing revocation races.
        Boolean active=jdbc.queryForObject("""
                select exists(select 1 from baf_membership m join baf_tenant t on t.id=m.tenant_id
                where m.tenant_id=? and m.id=? and m.organization_id=? and m.status='ACTIVE' and t.status='ACTIVE')
                """,Boolean.class,scope.tenantId(),scope.actorId(),scope.organizationId());
        if (!Boolean.TRUE.equals(active)) throw new AccessDeniedException("Membership is no longer active");
    }

    private void checkAuthority(TenantScope scope, UUID requestId) {
        var request=jdbc.queryForMap("select initiator_id,amount,currency from baf_request where tenant_id=? and organization_id=? and id=?",
                scope.tenantId(),scope.organizationId(),requestId);
        authority.require(scope,(UUID)request.get("initiator_id"),"expense.approve",(java.math.BigDecimal)request.get("amount"),(String)request.get("currency"));
    }

    private static String hash(String value) {
        try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
        catch (java.security.NoSuchAlgorithmException impossible) {throw new IllegalStateException(impossible);}
    }
    private static void conflict(String message) {throw new ResponseStatusException(HttpStatus.CONFLICT,message);}
}
