package com.justjava.justbaf.web;

import com.justjava.justbaf.expense.api.*;
import com.justjava.justbaf.tenant.api.WorkspaceAccess;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.Set;
import jakarta.servlet.http.HttpServletRequest;

@Controller
public class WorkspaceController {
    private final WorkspaceAccess access;
    private final ExpenseOperations expenses;
    public WorkspaceController(WorkspaceAccess access, ExpenseOperations expenses) {this.access=access;this.expenses=expenses;}

    @GetMapping("/workspace/catalogue")
    public String catalogue(@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        if (WorkspaceSession.selected(session)==null) return "redirect:/dashboard";
        model.addAttribute("expenseAvailable",access.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),expenses::available));
        return "catalogue";
    }

    @GetMapping("/workspace/requests")
    public String requests(@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        if (WorkspaceSession.selected(session)==null) return "redirect:/dashboard";
        model.addAttribute("requests",access.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),expenses::requests));
        return "requests";
    }

    @GetMapping("/workspace/expenses/new")
    public String startForm(@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        access.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),scope -> {
            if (!expenses.available(scope)) throw new IllegalArgumentException("Expense approval is not available");
            return null;
        });
        model.addAttribute("expense",new StartExpense("",null,UUID.randomUUID()));
        return "expense-form";
    }

    @PostMapping("/workspace/expenses")
    public String start(@AuthenticationPrincipal OidcUser user,HttpSession session,
                        @Valid @ModelAttribute("expense") StartExpense command,BindingResult errors,Model model,
                        HttpServletRequest request) {
        validateParameters(request,Set.of("purpose","amount","idempotencyKey","_csrf"));
        if (errors.hasErrors()) return "expense-form";
        try {
            UUID id=access.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),scope -> expenses.start(scope,command));
            return "redirect:/workspace/requests/"+id;
        } catch(IllegalArgumentException error) {
            errors.reject("expense.invalid",error.getMessage());
            return "expense-form";
        }
    }

    @GetMapping("/workspace/requests/{id}")
    public String detail(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        model.addAttribute("request",access.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),scope -> expenses.request(scope,id)));
        model.addAttribute("commandKey",UUID.randomUUID());
        return "request-detail";
    }

    @PostMapping("/workspace/requests/{id}/complete")
    public String complete(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session,
                           @Valid @ModelAttribute("decision") CompleteExpense command,BindingResult errors,Model model,
                           HttpServletRequest request) {
        validateParameters(request,Set.of("action","comments","expectedRevision","idempotencyKey","_csrf"));
        if (!errors.hasErrors()) {
            try {
                access.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),scope -> {
                    expenses.complete(scope,id,command); return null;
                });
                return "redirect:/workspace/requests/"+id;
            } catch (IllegalArgumentException error) {
                errors.reject("decision.invalid",error.getMessage());
            } catch (org.springframework.web.server.ResponseStatusException error) {
                if(error.getStatusCode().value()!=409) throw error;
                errors.reject("decision.changed","This request changed. Review the latest information before deciding again.");
            }
        }
        model.addAttribute("decisionError",errors.getAllErrors().getFirst().getDefaultMessage());
        model.addAttribute("request",access.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),scope -> expenses.request(scope,id)));
        model.addAttribute("commandKey",command.idempotencyKey());
        return "request-detail";
    }

    private void validateParameters(HttpServletRequest request,Set<String> permitted) {
        request.getParameterMap().forEach((name,values) -> {
            if (!permitted.contains(name) || values.length!=1)
                throw new IllegalArgumentException("Unexpected or duplicate form field");
        });
    }
}
