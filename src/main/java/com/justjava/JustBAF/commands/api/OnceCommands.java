package com.justjava.justbaf.commands.api;
import com.justjava.justbaf.tenant.api.TenantScope;
import java.util.UUID;
import java.util.function.Supplier;
/** Transactional command receipts; permissions are rechecked even on a replay. */
public interface OnceCommands {
    String execute(TenantScope scope,UUID key,String permission,String operation,String payload,Supplier<String> action);
}
