package com.justjava.justbaf.web;

import com.justjava.justbaf.objects.api.*;
import com.justjava.justbaf.release.api.*;
import com.justjava.justbaf.security.api.ConfigurationAccess;
import com.justjava.justbaf.tenant.api.*;
import jakarta.servlet.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.util.function.Function;

@Controller
public class ConfigurationInspectionController {
    private final WorkspaceAccess access;private final ObjectForms objects;private final PackageReleases releases;private final ConfigurationAccess permissions;
    public ConfigurationInspectionController(WorkspaceAccess access,ObjectForms objects,PackageReleases releases,ConfigurationAccess permissions) {
        this.access=access;this.objects=objects;this.releases=releases;this.permissions=permissions;
    }
    @GetMapping("/admin/configuration/schemas/{id}")
    public String schema(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        scope(user,session,s -> {permissions.require(s,"configuration.read");model.addAttribute("schema",objects.schema(s,id));model.addAttribute("forms",objects.forms(s).stream().filter(f -> f.schemaId().equals(id)).toList());return null;});
        return "configuration/inspect";
    }
    @GetMapping("/admin/configuration/forms/{id}")
    public String form(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        scope(user,session,s -> {permissions.require(s,"configuration.read");var form=objects.form(s,id);var schema=objects.schema(s,form.schemaId());
            model.addAttribute("schema",schema);model.addAttribute("form",form);model.addAttribute("forms",List.of(form));model.addAttribute("values",Map.of());
            var specs=new HashMap<String,FieldSpec>();schema.fields().forEach(f -> specs.put(f.key(),f));
            model.addAttribute("fields",form.fields().stream().map(f -> {var field=specs.get(f.key());int scale=field.type().equals("INTEGER")?0:field.scale()==null?2:field.scale();
                return new ManagedWorkflowController.RenderedField(field,f.editable(),java.math.BigDecimal.ONE.movePointLeft(scale).toPlainString());}).toList());return null;});
        return "configuration/inspect";
    }
    @GetMapping("/admin/configuration/packages/{id}/edit")
    public String edit(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        scope(user,session,s -> {permissions.require(s,"configuration.write");var draft=releases.draft(s,id);
            if(!draft.maker().equals(s.actorId()) || Set.of("APPROVED","PUBLISHED").contains(draft.state())) throw new org.springframework.security.access.AccessDeniedException("This draft cannot be edited");
            model.addAttribute("draft",draft);model.addAttribute("content",ConfigurationJson.write(draft.content()));return null;});return "configuration/edit";
    }
    @PostMapping("/admin/configuration/packages/{id}/edit")
    public String save(@PathVariable UUID id,@RequestParam long revision,@RequestParam String content,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model,HttpServletResponse response) {
        try {scope(user,session,s -> releases.revise(s,id,revision,ConfigurationJson.read(content,ProcessBlueprint.class)));return "redirect:/admin/configuration/packages/"+id;}
        catch(IllegalArgumentException ex) {response.setStatus(422);edit(id,user,session,model);model.addAttribute("content",content);model.addAttribute("error",ex.getMessage());return "configuration/edit";}
    }
    @GetMapping("/admin/configuration/packages/{key}/versions")
    public String versions(@PathVariable String key,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        scope(user,session,s -> {model.addAttribute("versions",releases.versions(s,key));model.addAttribute("canActivate",permissions.permits(s,"release.publish"));return null;});
        model.addAttribute("packageKey",key);return "configuration/versions";
    }
    @PostMapping("/admin/configuration/versions/{id}/activation")
    public String activate(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var key=scope(user,session,s -> {releases.activate(s,id);return releases.version(s,id).key();});return "redirect:/admin/configuration/packages/"+key+"/versions?activated";
    }
    private <T>T scope(OidcUser user,HttpSession session,Function<TenantScope,T> work) {return access.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),work);}
}
