package com.justjava.justbaf.workflow.api;
import com.justjava.justbaf.release.api.UserTaskBinding;
public record WorkflowTask(String id,String activityId,String title,String assignee,UserTaskBinding binding,boolean actionable) {}
