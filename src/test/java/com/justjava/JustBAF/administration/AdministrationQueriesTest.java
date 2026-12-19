package com.justjava.justbaf.administration;

import com.justjava.justbaf.administration.application.AdministrationQueries;
import com.justjava.justbaf.tenant.api.ActorIdentity;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AdministrationQueriesTest {
    @Test void disabledFeatureDoesNotReadAssignments() {
        var jdbc=mock(JdbcTemplate.class); var tx=mock(TransactionTemplate.class);
        var result=new AdministrationQueries(jdbc,tx,false).overview(new ActorIdentity("https://issuer.invalid","operator"),true,true);
        assertThat(result.enabled()).isFalse(); assertThat(result.platformAssigned()).isFalse(); assertThat(result.tenants()).isEmpty();
        verifyNoInteractions(jdbc,tx);
    }
    @Test void ordinaryUserNeverQueriesPrivilegedAssignments() {
        var jdbc=mock(JdbcTemplate.class); var tx=mock(TransactionTemplate.class);
        var result=new AdministrationQueries(jdbc,tx,true).overview(new ActorIdentity("https://issuer.invalid","operator"),false,false);
        assertThat(result.platformAssigned()).isFalse(); assertThat(result.tenants()).isEmpty(); verifyNoInteractions(jdbc,tx);
    }
}
