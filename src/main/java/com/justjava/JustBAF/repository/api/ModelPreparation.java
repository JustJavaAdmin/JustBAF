package com.justjava.justbaf.repository.api;
import java.util.*;
public interface ModelPreparation {
    PreparedModel prepare(byte[] original,Set<String> userTasks,Map<String,String> serviceTasks,Set<String> routingVariables,Map<String,String> endOutcomes);
}
