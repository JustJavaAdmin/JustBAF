package com.justjava.justbaf.release.api;
import java.util.*;
public record UserTaskBinding(UUID formId,String assignment,String authorityAction,String amountField,
                              String currencyField,List<String> actions,String outcomeVariable,boolean preventSelfApproval) {
    public UserTaskBinding {actions=actions==null?List.of():List.copyOf(actions);}
}
