package com.justjava.justbaf.repository;

import com.justjava.justbaf.repository.application.SecureBpmnInspector;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import java.nio.charset.StandardCharsets;
import static org.assertj.core.api.Assertions.*;

class SecureBpmnInspectorTest {
    private final SecureBpmnInspector inspector=new SecureBpmnInspector();
    @Test void inventoriesRealFixtureWithoutChangingBytes() throws Exception {
        byte[] xml=new ClassPathResource("reference/expense-approval.bpmn20.xml").getContentAsByteArray();
        var result=inspector.inspect(xml);
        assertThat(result.processKey()).isEqualTo("expenseApproval");
        assertThat(result.activities()).hasSize(3);
        assertThat(inspector.inspect(xml).checksum()).isEqualTo(result.checksum()).hasSize(64);
    }
    @Test void rejectsExternalEntities() {
        byte[] xml="<!DOCTYPE definitions [<!ENTITY xxe SYSTEM 'file:///etc/passwd'>]><definitions>&xxe;</definitions>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> inspector.inspect(xml)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void rejectsExecutableExtensionsAndScripts() {
        assertThatThrownBy(() -> inspector.inspect(model("<scriptTask id='evil'/>"))).hasMessageContaining("Unsupported");
        assertThatThrownBy(() -> inspector.inspect(model("<serviceTask id='evil' xmlns:f='http://flowable.org/bpmn' f:class='java.lang.Runtime'/>")))
                .hasMessageContaining("hooks");
        assertThatThrownBy(() -> inspector.inspect(model("<serviceTask id='evil' xmlns:a='http://activiti.org/bpmn' a:class='java.lang.Runtime'/>")))
                .hasMessageContaining("namespaced");
    }
    @Test void rejectsDuplicateIdsAndOversizedModels() {
        assertThatThrownBy(() -> inspector.inspect(model("<userTask id='same'/><userTask id='same'/>")))
                .hasMessageContaining("unique");
        assertThatThrownBy(() -> inspector.inspect(new byte[1_048_577])).hasMessageContaining("MiB");
    }
    private byte[] model(String body) {
        return ("<definitions xmlns='http://www.omg.org/spec/BPMN/20100524/MODEL'><process id='test'>"+body+"</process></definitions>")
                .getBytes(StandardCharsets.UTF_8);
    }
}
