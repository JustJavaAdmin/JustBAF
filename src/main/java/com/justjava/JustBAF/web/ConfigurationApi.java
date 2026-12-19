package com.justjava.justbaf.web;

import com.justjava.justbaf.objects.api.*;
import com.justjava.justbaf.release.api.*;
import com.justjava.justbaf.workflow.api.*;
import com.justjava.justbaf.security.api.ConfigurationAccess;
import com.justjava.justbaf.tenant.api.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import java.net.URI;
import java.util.*;
import java.util.function.Function;

/** Session-authenticated /api/v1 contracts. CSRF remains enabled on every mutation. */
@RestController
@RequestMapping("/api/v1")
public class ConfigurationApi {
    private final WorkspaceAccess access;private final ObjectForms objects;private final PackageReleases releases;
    private final ManagedWorkflows workflows;private final ConfigurationAccess permissions;
    public ConfigurationApi(WorkspaceAccess access,ObjectForms objects,PackageReleases releases,ManagedWorkflows workflows,ConfigurationAccess permissions) {
        this.access=access;this.objects=objects;this.releases=releases;this.workflows=workflows;this.permissions=permissions;
    }
    public record SchemaInput(String key,String title,List<FieldSpec> fields) {}
    public record FormInput(String key,String title,UUID schemaId,List<FormField> fields) {}
    public record EditInput(Long revision,ProcessBlueprint blueprint) {}
    public record TestInput(Long revision,List<ProcessScenario> scenarios) {}
    public record ReviewInput(Long revision,String checksum) {}
    public record StartInput(String packageKey,UUID commandKey,Map<String,Object> values,UUID expectedVersion) {}
    public record CompleteInput(String taskId,String action,String comments,Long expectedRevision,UUID commandKey,Map<String,Object> values) {}
    public record ServiceView(UUID id,String key,String title,int version) {}
    public record TaskView(String id,String title,boolean actionable,List<String> actions) {}
    public record InstanceView(UUID id,ServiceView service,BusinessObject object,String outcome,List<TaskView> tasks,List<WorkflowAction> history) {}
    @GetMapping("/configuration/schemas")
    public List<SchemaVersion> schemas(@AuthenticationPrincipal OidcUser user,HttpSession session) {return scope(user,session,s -> {read(s);return objects.schemas(s);});}
    @GetMapping("/configuration/schemas/{id}")
    public SchemaVersion schema(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session) {return scope(user,session,s -> {read(s);return objects.schema(s,id);});}
    @PostMapping(value="/configuration/schemas",consumes="application/json")
    public ResponseEntity<SchemaVersion> schema(@RequestBody String body,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var input=ConfigurationJson.read(body,SchemaInput.class);var saved=scope(user,session,s -> objects.registerSchema(s,input.key(),input.title(),input.fields()));
        return ResponseEntity.created(URI.create("/api/v1/configuration/schemas/"+saved.id())).body(saved);
    }
    @GetMapping("/configuration/forms")
    public List<FormVersion> forms(@AuthenticationPrincipal OidcUser user,HttpSession session) {return scope(user,session,s -> {read(s);return objects.forms(s);});}
    @GetMapping("/configuration/forms/{id}")
    public FormVersion form(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session) {return scope(user,session,s -> {read(s);return objects.form(s,id);});}
    @PostMapping(value="/configuration/forms",consumes="application/json")
    public ResponseEntity<FormVersion> form(@RequestBody String body,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var input=ConfigurationJson.read(body,FormInput.class);var saved=scope(user,session,s -> objects.registerForm(s,input.key(),input.title(),input.schemaId(),input.fields()));
        return ResponseEntity.created(URI.create("/api/v1/configuration/forms/"+saved.id())).body(saved);
    }
    @GetMapping("/configuration/packages")
    public List<PackageDraft> drafts(@AuthenticationPrincipal OidcUser user,HttpSession session) {return scope(user,session,releases::drafts);}
    @GetMapping("/configuration/packages/{id}")
    public PackageDraft draft(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session) {return scope(user,session,s -> releases.draft(s,id));}
    @PostMapping(value="/configuration/packages",consumes="application/json")
    public ResponseEntity<PackageDraft> create(@RequestBody String body,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var input=ConfigurationJson.read(body,ProcessBlueprint.class);var saved=scope(user,session,s -> releases.create(s,input));
        return ResponseEntity.created(URI.create("/api/v1/configuration/packages/"+saved.id())).body(saved);
    }
    @PutMapping(value="/configuration/packages/{id}",consumes="application/json")
    public PackageDraft edit(@PathVariable UUID id,@RequestBody String body,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var input=ConfigurationJson.read(body,EditInput.class);long revision=revision(input.revision());return scope(user,session,s -> releases.revise(s,id,revision,input.blueprint()));
    }
    @PostMapping(value="/configuration/packages/{id}/tests",consumes="application/json")
    public ScenarioReport test(@PathVariable UUID id,@RequestBody String body,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var input=ConfigurationJson.read(body,TestInput.class);long revision=revision(input.revision());return scope(user,session,s -> releases.test(s,id,revision,input.scenarios()));
    }
    @PostMapping(value="/configuration/packages/{id}/approval",consumes="application/json")
    public ResponseEntity<Void> approve(@PathVariable UUID id,@RequestBody String body,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var input=ConfigurationJson.read(body,ReviewInput.class);long revision=revision(input.revision());scope(user,session,s -> {releases.approve(s,id,revision,input.checksum());return null;});return ResponseEntity.noContent().build();
    }
    @PostMapping(value="/configuration/packages/{id}/review",consumes="application/json")
    public ResponseEntity<Void> review(@PathVariable UUID id,@RequestBody String body,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var input=ConfigurationJson.read(body,ReviewInput.class);long revision=revision(input.revision());scope(user,session,s -> {releases.requestReview(s,id,revision,input.checksum());return null;});return ResponseEntity.noContent().build();
    }
    @PostMapping(value="/configuration/packages/{id}/publication",consumes="application/json")
    public PublishedPackage publish(@PathVariable UUID id,@RequestBody String body,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var input=ConfigurationJson.read(body,ReviewInput.class);long revision=revision(input.revision());return scope(user,session,s -> releases.publish(s,id,revision,input.checksum()));
    }
    @PostMapping("/configuration/versions/{id}/activation")
    public ResponseEntity<Void> activate(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        scope(user,session,s -> {releases.activate(s,id);return null;});return ResponseEntity.noContent().build();
    }
    @GetMapping("/services")
    public List<ServiceView> catalogue(@AuthenticationPrincipal OidcUser user,HttpSession session) {return scope(user,session,s -> releases.catalogue(s).stream().map(ConfigurationApi::serviceView).toList());}
    @GetMapping("/process-instances")
    public List<InstanceView> instances(@AuthenticationPrincipal OidcUser user,HttpSession session) {return scope(user,session,s -> workflows.instances(s).stream().map(ConfigurationApi::instanceView).toList());}
    @GetMapping("/process-instances/{id}")
    public InstanceView instance(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session) {return scope(user,session,s -> instanceView(workflows.instance(s,id)));}
    @PostMapping(value="/process-instances",consumes="application/json")
    public ResponseEntity<Map<String,UUID>> start(@RequestBody String body,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var input=ConfigurationJson.read(body,StartInput.class);UUID id=scope(user,session,s -> input.expectedVersion()==null
                ?workflows.start(s,input.packageKey(),input.commandKey(),input.values())
                :workflows.start(s,input.packageKey(),input.expectedVersion(),input.commandKey(),input.values()));
        return ResponseEntity.created(URI.create("/api/v1/process-instances/"+id)).body(Map.of("id",id));
    }
    @PostMapping(value="/process-instances/{id}/completion",consumes="application/json")
    public ResponseEntity<Void> complete(@PathVariable UUID id,@RequestBody String body,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        var input=ConfigurationJson.read(body,CompleteInput.class);long revision=revision(input.expectedRevision());
        if(input.taskId()==null || input.taskId().isBlank() || input.taskId().length()>255) throw new IllegalArgumentException("A bounded task identity is required");
        scope(user,session,s -> {workflows.complete(s,id,input.taskId(),input.action(),Objects.requireNonNullElse(input.comments(),""),revision,input.commandKey(),input.values());return null;});
        return ResponseEntity.noContent().build();
    }
    private <T> T scope(OidcUser user,HttpSession session,Function<TenantScope,T> callback) {return access.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),callback);}
    private void read(TenantScope scope) {if(!permissions.permits(scope,"configuration.read")) throw new org.springframework.security.access.AccessDeniedException("Configuration read is not granted");}
    private static long revision(Long value) {if(value==null || value<0) throw new IllegalArgumentException("An expected revision is required");return value;}
    private static ServiceView serviceView(PublishedPackage p) {return new ServiceView(p.id(),p.key(),p.title(),p.version());}
    private static InstanceView instanceView(WorkflowInstance i) {return new InstanceView(i.id(),serviceView(i.process()),i.object(),i.outcome(),
            i.tasks().stream().map(t -> new TaskView(t.id(),t.title(),t.actionable(),t.actionable()?t.binding().actions():List.of())).toList(),i.history());}
}
