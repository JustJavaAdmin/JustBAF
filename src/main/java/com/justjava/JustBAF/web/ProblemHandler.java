package com.justjava.justbaf.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.UUID;
import com.justjava.justbaf.security.api.SecurityDenials;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class ProblemHandler {
    private final SecurityDenials denials;
    private final com.justjava.justbaf.tenant.api.WorkspaceAccess workspaces;
    private final com.justjava.justbaf.security.api.ConfigurationAccess permissions;
    private final org.thymeleaf.TemplateEngine templates;
    public ProblemHandler(SecurityDenials denials,com.justjava.justbaf.tenant.api.WorkspaceAccess workspaces,
                          com.justjava.justbaf.security.api.ConfigurationAccess permissions,org.thymeleaf.TemplateEngine templates) {
        this.denials=denials;this.workspaces=workspaces;this.permissions=permissions;
        this.templates=templates;
    }

    @ModelAttribute
    void workspaceLabel(HttpServletRequest request,Model model,Authentication authentication) {
        var session=request.getSession(false);
        model.addAttribute("workspaceName",session==null?null:session.getAttribute("workspaceName"));
        model.addAttribute("statusLabels",java.util.Map.of("DRAFT","Draft","VALIDATED","Ready for scenarios","TESTED","Scenario checks passed","REVIEW","Awaiting independent review","APPROVED","Approved","PUBLISHED","Published","PENDING","Awaiting action","REJECTED","Rejected","COMPLETED","Completed"));
        java.util.Map<String,Boolean> navigation=java.util.Map.of();
        if(session!=null && WorkspaceSession.selected(session)!=null && authentication!=null && authentication.getPrincipal() instanceof OidcUser user) {
            try {navigation=workspaces.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),s -> java.util.Map.of(
                    "configuration",permissions.permits(s,"configuration.read"),"authority",permissions.permits(s,"authority.manage"),"audit",permissions.permits(s,"audit.read")));}
            catch(AccessDeniedException ignored) { /* Actual protected commands independently reauthorize. */ }
        }
        model.addAttribute("configurationAccess",navigation.getOrDefault("configuration",false));
        model.addAttribute("authorityAccess",navigation.getOrDefault("authority",false));
        model.addAttribute("auditAccess",navigation.getOrDefault("audit",false));
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseBody
    org.springframework.http.ResponseEntity<?> denied(AccessDeniedException error,Authentication authentication,HttpServletRequest request) {
        UUID correlation=UUID.randomUUID();
        if (authentication!=null && authentication.getPrincipal() instanceof OidcUser user)
            denials.record(user.getIssuer().toString(),user.getSubject(),request.getRequestURI(),correlation);
        ProblemDetail detail=problem(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "This action is not available in your current workspace.");
        detail.setProperty("correlationId",correlation);
        return response(request,detail);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseBody
    org.springframework.http.ResponseEntity<?> invalid(IllegalArgumentException error,HttpServletRequest request) {
        return response(request,problem(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_FAILED", error.getMessage()));
    }

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    @ResponseBody
    org.springframework.http.ResponseEntity<?> unavailable(org.springframework.web.server.ResponseStatusException error,HttpServletRequest request) {
        var detail=ProblemDetail.forStatusAndDetail(error.getStatusCode(),error.getReason()==null?"This item is unavailable or has changed. Refresh your workspace before continuing.":error.getReason());
        detail.setProperty("correlationId",UUID.randomUUID());return response(request,detail);
    }
    private org.springframework.http.ResponseEntity<?> response(HttpServletRequest request,ProblemDetail detail) {
        if(!request.getRequestURI().startsWith("/api/") && java.util.Optional.ofNullable(request.getHeader("Accept")).orElse("").contains("text/html")) {
            var context=new org.thymeleaf.context.Context();context.setVariable("detail",detail.getDetail());
            context.setVariable("reference",detail.getProperties().get("correlationId"));
            return org.springframework.http.ResponseEntity.status(detail.getStatus()).contentType(new org.springframework.http.MediaType("text","html",java.nio.charset.StandardCharsets.UTF_8)).body(templates.process("experience-error",context));
        }
        return org.springframework.http.ResponseEntity.status(detail.getStatus()).body(detail);
    }

    private ProblemDetail problem(HttpStatus status, String code, String message) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setProperty("code", code);
        detail.setProperty("correlationId", UUID.randomUUID());
        return detail;
    }
}
