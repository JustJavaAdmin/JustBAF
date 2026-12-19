package com.justjava.justbaf.release.api;
import java.util.*;
public record ProcessBlueprint(String key,String title,String originalBpmn,UUID startFormId,
                               Map<String,UserTaskBinding> userTasks,Map<String,String> serviceTasks,Map<String,String> endOutcomes) {
    public ProcessBlueprint {
        userTasks=userTasks==null?Map.of():Collections.unmodifiableMap(new TreeMap<>(userTasks));
        serviceTasks=serviceTasks==null?Map.of():Collections.unmodifiableMap(new TreeMap<>(serviceTasks));
        endOutcomes=endOutcomes==null?Map.of():Collections.unmodifiableMap(new TreeMap<>(endOutcomes));
    }
}
