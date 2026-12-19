package com.justjava.justbaf.workflow.api;
import com.justjava.justbaf.objects.api.BusinessObject;
import com.justjava.justbaf.release.api.PublishedPackage;
import java.util.*;
public record WorkflowInstance(UUID id,PublishedPackage process,BusinessObject object,String outcome,List<WorkflowTask> tasks,List<WorkflowAction> history) {}
