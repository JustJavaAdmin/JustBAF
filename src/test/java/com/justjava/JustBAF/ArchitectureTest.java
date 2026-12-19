package com.justjava.justbaf;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
class ArchitectureTest {
    @Test void modulesRespectPublicContracts() { ApplicationModules.of(JustBafApplication.class).verify(); }
}
