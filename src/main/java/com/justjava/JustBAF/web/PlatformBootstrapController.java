package com.justjava.justbaf.web;

import com.justjava.justbaf.administration.api.PlatformBootstrap;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Set;
import java.util.UUID;

@Controller
public class PlatformBootstrapController {
    public record Command(@NotNull UUID commandKey) {}
    private static final tools.jackson.databind.json.JsonMapper JSON=tools.jackson.databind.json.JsonMapper.builder()
        .enable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
            tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .enable(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
    private final PlatformBootstrap bootstrap;
    public PlatformBootstrapController(PlatformBootstrap bootstrap) {this.bootstrap=bootstrap;}
    private PlatformBootstrap.Principal actor(OidcUser user,Authentication authentication) {
        boolean eligible=authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_JUSTBAF_PLATFORM_ADMIN"));

        System.out.println("ACR Value "+user.getIdToken().getClaimAsString("acr"));
        return new PlatformBootstrap.Principal(WorkspaceSession.identity(user),eligible,
            user.getIdToken().getClaimAsString("acr"),user.getIdToken().getClaimAsInstant("auth_time"));
    }
    @GetMapping("/platform/setup")
    public String page(@AuthenticationPrincipal OidcUser user,Authentication authentication,Model model) {
        model.addAttribute("readiness",bootstrap.readiness(actor(user,authentication)));
        model.addAttribute("commandKey",UUID.randomUUID());
        return "administration/bootstrap";
    }
    @PostMapping("/platform/setup")
    public String consume(@AuthenticationPrincipal OidcUser user,Authentication authentication,
                          @RequestParam UUID commandKey,HttpServletRequest request,jakarta.servlet.http.HttpServletResponse response,Model model) {
        request.getParameterMap().forEach((name,values) -> {
            if (!Set.of("commandKey","_csrf").contains(name) || values.length!=1)
                throw new IllegalArgumentException("Unexpected or duplicate bootstrap field");
        });
        try {
            model.addAttribute("result",bootstrap.consume(actor(user,authentication),commandKey));
            model.addAttribute("readiness",new PlatformBootstrap.Readiness("CONSUMED"));
        } catch(ResponseStatusException error) {
            model.addAttribute("setupError",error.getReason());
            model.addAttribute("readiness",new PlatformBootstrap.Readiness("RETRY"));
            model.addAttribute("commandKey",commandKey);
            response.setStatus(error.getStatusCode().value());
        }
        return "administration/bootstrap";
    }
    @GetMapping("/api/v1/platform/bootstrap") @ResponseBody
    public PlatformBootstrap.Readiness readiness(@AuthenticationPrincipal OidcUser user,Authentication authentication) {
        return bootstrap.readiness(actor(user,authentication));
    }
    @PostMapping(value="/api/v1/platform/bootstrap",consumes="application/json") @ResponseBody
    public ResponseEntity<PlatformBootstrap.Result> consumeApi(@AuthenticationPrincipal OidcUser user,Authentication authentication,
                                                             @RequestBody String body) {
        if (body==null || body.length()>2048) throw new IllegalArgumentException("Bootstrap command must be a bounded JSON object");
        Command command;
        try { command=JSON.readValue(body,Command.class); }
        catch(RuntimeException error) {throw new IllegalArgumentException("Bootstrap command must contain only one UUID commandKey");}
        if (command==null || command.commandKey()==null) throw new IllegalArgumentException("A command key is required");
        var result=bootstrap.consume(actor(user,authentication),command.commandKey());
        return ResponseEntity.status(result.replayed()?200:201).body(result);
    }
}
