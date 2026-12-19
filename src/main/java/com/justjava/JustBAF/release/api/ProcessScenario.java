package com.justjava.justbaf.release.api;
import java.util.*;
public record ProcessScenario(String name,Map<String,Object> startData,List<Step> steps,String expectedOutcome) {
    public record Step(String activityId,String action,Map<String,Object> fields) {}
}
