package com.justjava.justbaf.web;

import com.justjava.justbaf.workflow.api.*;
import com.justjava.justbaf.release.api.PackageReleases;
import com.justjava.justbaf.objects.api.*;
import com.justjava.justbaf.tenant.api.*;
import jakarta.servlet.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;

@Controller
public class ManagedWorkflowController {
    private final WorkspaceAccess workspaces;private final PackageReleases releases;private final ObjectForms objects;private final ManagedWorkflows workflows;
    private final com.justjava.justbaf.security.api.ConfigurationAccess permissions;
    public ManagedWorkflowController(WorkspaceAccess workspaces,PackageReleases releases,ObjectForms objects,ManagedWorkflows workflows,com.justjava.justbaf.security.api.ConfigurationAccess permissions) {
        this.workspaces=workspaces;this.releases=releases;this.objects=objects;this.workflows=workflows;
        this.permissions=permissions;
    }
    public record RenderedField(FieldSpec field,boolean editable,String step) {}
    @GetMapping("/workspace/services")
    public String catalogue(@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        if(WorkspaceSession.selected(session)==null) return "redirect:/dashboard";
        scoped(user,session,s -> {model.addAttribute("services",releases.catalogue(s));model.addAttribute("canInitiate",permissions.permits(s,"service.initiate"));return null;});return "managed/catalogue";
    }
    @GetMapping("/workspace/services/{key}/start")
    public String startForm(@PathVariable String key,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        scoped(user,session,s -> {startModel(s,key,Map.of(),UUID.randomUUID(),model);return null;});return "managed/start";
    }
    @PostMapping("/workspace/services/{key}/instances")
    public String start(@PathVariable String key,@RequestParam UUID commandKey,@RequestParam UUID expectedVersion,@AuthenticationPrincipal OidcUser user,HttpSession session,HttpServletRequest request,Model model) {
        Map<String,Object> values=fields(request,Set.of("commandKey","expectedVersion","_csrf"));
        try {UUID id=scoped(user,session,s -> workflows.start(s,key,expectedVersion,commandKey,values));return "redirect:/workspace/workflows/"+id;}
        catch(IllegalArgumentException ex) {model.addAttribute("error",ex.getMessage());scoped(user,session,s -> {startModel(s,key,values,commandKey,model);return null;});return "managed/start";}
        catch(org.springframework.web.server.ResponseStatusException ex) {
            if(ex.getStatusCode().value()!=409) throw ex;
            model.addAttribute("error",ex.getReason());scoped(user,session,s -> {startModel(s,key,values,commandKey,model);return null;});return "managed/start";
        }
    }
    @GetMapping("/workspace/workflows")
    public String instances(@RequestParam(required=false) UUID before,@RequestParam(defaultValue="all") String view,@RequestParam(defaultValue="0") int taskPage,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        if(WorkspaceSession.selected(session)==null) return "redirect:/dashboard";
        if(!Set.of("all","initiated","assigned").contains(view)) throw new IllegalArgumentException("Choose all requests, assigned tasks or your initiated requests");
        var page=scoped(user,session,s -> view.equals("assigned")?workflows.assignedSummaries(s,taskPage):workflows.summaries(s,before,view.equals("initiated")));
        model.addAttribute("page",page==null?new WorkflowPage(List.of(),null):page);model.addAttribute("view",view);return "managed/instances";
    }
    @GetMapping("/workspace/workflows/{id}")
    public String detail(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        scoped(user,session,s -> {detailModel(s,id,Map.of(),model);return null;});return "managed/detail";
    }
    @PostMapping("/workspace/workflows/{id}/tasks/{taskId}/complete")
    public String complete(@PathVariable UUID id,@PathVariable String taskId,@RequestParam String action,
                           @RequestParam(defaultValue="") String comments,@RequestParam long revision,@RequestParam UUID commandKey,
                           @AuthenticationPrincipal OidcUser user,HttpSession session,HttpServletRequest request,Model model) {
        var values=fields(request,Set.of("action","comments","revision","commandKey","_csrf"));
        try {scoped(user,session,s -> {workflows.complete(s,id,taskId,action,comments,revision,commandKey,values);return null;});return "redirect:/workspace/workflows/"+id;}
        catch(IllegalArgumentException ex) {model.addAttribute("error",ex.getMessage());model.addAttribute("comments",comments);model.addAttribute("selectedAction",action);
            scoped(user,session,s -> {detailModel(s,id,values,model);return null;});model.addAttribute("commandKey",commandKey);return "managed/detail";}
        catch(org.springframework.web.server.ResponseStatusException ex) {
            if(ex.getStatusCode().value()!=409) throw ex;
            scoped(user,session,s -> {detailModel(s,id,Map.of(),model);return null;});
            model.addAttribute("error","This request changed. The latest information is shown; review it before confirming again. "+ex.getReason());
            model.addAttribute("comments",comments);model.addAttribute("selectedAction",action);return "managed/detail";
        }
    }
    private void startModel(TenantScope s,String key,Map<String,Object> data,UUID command,Model model) {
        var process=releases.active(s,key);var form=objects.form(s,process.content().startFormId());
        model.addAttribute("service",process);model.addAttribute("form",form);model.addAttribute("fields",render(s,form,false));
        model.addAttribute("values",data);model.addAttribute("commandKey",command);
    }
    private void detailModel(TenantScope s,UUID id,Map<String,Object> submitted,Model model) {
        var instance=workflows.instance(s,id);var selected=instance.tasks().stream().filter(WorkflowTask::actionable).findFirst().orElse(null);
        UUID formId=selected==null?instance.process().content().startFormId():selected.binding().formId();
        var form=objects.form(s,formId);var values=new LinkedHashMap<>(instance.object().data());
        for(var f:form.fields()) if(f.editable() && selected!=null && submitted.containsKey(f.key())) values.put(f.key(),submitted.get(f.key()));
        model.addAttribute("instance",instance);model.addAttribute("task",selected);model.addAttribute("form",form);
        model.addAttribute("fields",render(s,form,selected==null));model.addAttribute("values",values);model.addAttribute("commandKey",UUID.randomUUID());
        if(selected==null) {
            var schema=objects.schema(s,instance.object().schemaId());
            model.addAttribute("fields",schema.fields().stream().filter(f -> instance.object().data().containsKey(f.key()))
                    .map(f -> new RenderedField(f,false,"1")).toList());
        }
    }
    private List<RenderedField> render(TenantScope s,FormVersion form,boolean readOnly) {
        var schema=objects.schema(s,form.schemaId());var definitions=new HashMap<String,FieldSpec>();schema.fields().forEach(f -> definitions.put(f.key(),f));
        return form.fields().stream().map(f -> {var spec=definitions.get(f.key());int scale=spec.type().equals("INTEGER")?0:spec.scale()==null?2:spec.scale();
            return new RenderedField(spec,f.editable()&&!readOnly,BigDecimal.ONE.movePointLeft(scale).toPlainString());}).toList();
    }
    private static Map<String,Object> fields(HttpServletRequest request,Set<String> meta) {
        var values=new LinkedHashMap<String,Object>();
        request.getParameterMap().forEach((key,array) -> {
            if(array.length!=1) throw new IllegalArgumentException("Duplicate form fields are prohibited");
            if(key.startsWith("data.") && key.substring(5).matches("[a-z][A-Za-z0-9]{0,63}")) values.put(key.substring(5),array[0]);
            else if(!meta.contains(key)) throw new IllegalArgumentException("Unexpected form field");
        });return values;
    }
    private <T> T scoped(OidcUser user,HttpSession session,Function<TenantScope,T> callback) {return workspaces.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),callback);}
}
