package com.justjava.justbaf.workflow.api;
import java.util.*;
public record WorkflowPage(List<WorkflowSummary> items,UUID nextCursor,Integer nextTaskPage) {
    public WorkflowPage {items=List.copyOf(items);}
    public WorkflowPage(List<WorkflowSummary> items,UUID nextCursor) {this(items,nextCursor,null);}
}
