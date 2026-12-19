package com.justjava.justbaf;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.springframework.core.io.ClassPathResource;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(OfflineIdentityConfiguration.class)
class EngineTransactionTest {
    @Autowired RepositoryService repository;
    @Autowired RuntimeService runtime;
    @Autowired TaskService tasks;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transactions;

    @Test void businessWriteAndEngineStartRollBackTogether() throws Exception {
        jdbc.execute("create table if not exists transaction_probe(id varchar(80) primary key)");
        byte[] model=new ClassPathResource("reference/expense-approval.bpmn20.xml").getContentAsByteArray();
        var deployment=repository.createDeployment().tenantId("tenant-a").addBytes("expense.bpmn20.xml",model).deploy();
        String definition=repository.createProcessDefinitionQuery().deploymentId(deployment.getId()).singleResult().getId();
        assertThatThrownBy(() -> transactions.executeWithoutResult(status -> {
            jdbc.update("insert into transaction_probe(id) values ('start-rollback')");
            runtime.startProcessInstanceById(definition,"start-rollback");
            throw new IllegalStateException("injected after engine start");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("select count(*) from transaction_probe where id='start-rollback'",Integer.class)).isZero();
        assertThat(runtime.createProcessInstanceQuery().processInstanceBusinessKey("start-rollback").count()).isZero();
        repository.deleteDeployment(deployment.getId(),true);
    }

    @Test void taskCompletionAndEvidenceRollBackTogether() throws Exception {
        jdbc.execute("create table if not exists transaction_probe(id varchar(80) primary key)");
        var deployment=repository.createDeployment().tenantId("tenant-b")
                .addBytes("expense.bpmn20.xml",new ClassPathResource("reference/expense-approval.bpmn20.xml").getContentAsByteArray()).deploy();
        String definition=repository.createProcessDefinitionQuery().deploymentId(deployment.getId()).singleResult().getId();
        var instance=runtime.startProcessInstanceById(definition,"completion-rollback");
        var task=tasks.createTaskQuery().processInstanceId(instance.getId()).singleResult();
        assertThatThrownBy(() -> transactions.executeWithoutResult(status -> {
            jdbc.update("insert into transaction_probe(id) values ('completion-rollback')");
            tasks.complete(task.getId());
            throw new IllegalStateException("injected after task complete");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(tasks.createTaskQuery().taskId(task.getId()).count()).isOne();
        assertThat(jdbc.queryForObject("select count(*) from transaction_probe where id='completion-rollback'",Integer.class)).isZero();
        repository.deleteDeployment(deployment.getId(),true);
    }
}
