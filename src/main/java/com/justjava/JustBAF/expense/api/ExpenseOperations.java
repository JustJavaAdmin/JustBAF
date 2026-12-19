package com.justjava.justbaf.expense.api;
import com.justjava.justbaf.tenant.api.TenantScope;
import java.util.List;
import java.util.UUID;
public interface ExpenseOperations {
    boolean available(TenantScope scope);
    List<ExpenseRequest> requests(TenantScope scope);
    ExpenseRequest request(TenantScope scope, UUID id);
    UUID start(TenantScope scope, StartExpense command);
    void complete(TenantScope scope, UUID id, CompleteExpense command);
}
