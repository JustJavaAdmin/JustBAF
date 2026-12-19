package com.justjava.justbaf.repository;

import com.justjava.justbaf.repository.application.*;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class ModelPreparationTest {
    private final ManagedModelPreparation preparation=new ManagedModelPreparation(new SecureBpmnInspector());
    private byte[] model() throws Exception {return new ClassPathResource("reference/managed-expense.bpmn20.xml").getContentAsByteArray();}
    @Test void preparationIsDeterministicAndAddsOnlyApprovedHooks() throws Exception {
        var first=preparation.prepare(model(),Set.of("approveExpense"),Map.of("notifyRequester","notification.enqueue"),Set.of("approved"),Map.of("approvedEnd","APPROVED","rejectedEnd","REJECTED"));
        var second=preparation.prepare(model(),Set.of("approveExpense"),Map.of("notifyRequester","notification.enqueue"),Set.of("approved"),Map.of("approvedEnd","APPROVED","rejectedEnd","REJECTED"));
        assertThat(first.xml()).isEqualTo(second.xml());assertThat(first.checksum()).isEqualTo(second.checksum());
        assertThat(new String(first.xml(),StandardCharsets.UTF_8)).contains("justBafTaskListener","justBafActivityDelegate");
        assertThat(new String(model(),StandardCharsets.UTF_8)).doesNotContain("justBafTaskListener");
    }
    @Test void missingBindingAndUnknownRoutingVariableFailClosed() throws Exception {
        byte[] model=model();
        assertThatThrownBy(() -> preparation.prepare(model,Set.of(),Map.of("notifyRequester","notification.enqueue"),Set.of("approved"),Map.of("approvedEnd","APPROVED","rejectedEnd","REJECTED"))).hasMessageContaining("binding");
        assertThatThrownBy(() -> preparation.prepare(model,Set.of("approveExpense"),Map.of("notifyRequester","notification.enqueue"),Set.of(),Map.of("approvedEnd","APPROVED","rejectedEnd","REJECTED"))).hasMessageContaining("Routing variable");
    }
    @Test void unregisteredCapabilitiesCannotBePrepared() throws Exception {
        byte[] model=model();assertThatThrownBy(() -> preparation.prepare(model,Set.of("approveExpense"),Map.of("notifyRequester","payment.execute"),Set.of("approved"),Map.of("approvedEnd","APPROVED","rejectedEnd","REJECTED"))).hasMessageContaining("registered");
    }
    @Test void synchronousLoopsAreRejectedBeforeEngineExecution() throws Exception {
        String xml=new String(model(),StandardCharsets.UTF_8).replace("targetRef=\"approvedEnd\"","targetRef=\"approveExpense\"");
        assertThatThrownBy(() -> preparation.prepare(xml.getBytes(StandardCharsets.UTF_8),Set.of("approveExpense"),Map.of("notifyRequester","notification.enqueue"),Set.of("approved"),Map.of("approvedEnd","APPROVED","rejectedEnd","REJECTED"))).isInstanceOf(IllegalArgumentException.class);
    }
}
