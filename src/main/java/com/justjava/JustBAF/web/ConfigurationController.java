package com.justjava.justbaf.web;

import com.justjava.justbaf.objects.api.*;
import com.justjava.justbaf.release.api.*;
import com.justjava.justbaf.repository.api.ModelInspector;
import com.justjava.justbaf.security.api.ConfigurationAccess;
import com.justjava.justbaf.tenant.api.*;
import jakarta.servlet.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;

@Controller
public class ConfigurationController {
    @ExceptionHandler(IllegalArgumentException.class)
    public org.springframework.web.servlet.ModelAndView invalidConfiguration(IllegalArgumentException error,HttpServletRequest request,org.springframework.security.core.Authentication authentication) {
        if(authentication!=null && authentication.getPrincipal() instanceof OidcUser user) {
            var model=new org.springframework.ui.ExtendedModelMap();String view=null;
            var input=new LinkedHashMap<String,String>();request.getParameterMap().forEach((k,v) -> {if(!k.equals("_csrf") && v.length==1) input.put(k,v[0]);});
            var session=request.getSession();String path=request.getRequestURI();
            if(path.equals("/admin/configuration/packages")) view=packageForm(user,session,model);
            else if(path.equals("/admin/configuration/forms") && input.containsKey("schemaId")) view=formDesigner(UUID.fromString(input.get("schemaId")),user,session,model);
            else if(path.matches("/admin/configuration/packages/[a-fA-F0-9-]{36}/test")) {
                UUID id=UUID.fromString(path.split("/")[4]);view=detail(id,user,session,model);model.addAttribute("scenarios",input.get("scenarios"));
            }
            if(view!=null) {
                input.put("_submitted","true");model.addAttribute("input",input);model.addAttribute("error",error.getMessage());
                var result=new org.springframework.web.servlet.ModelAndView(view,model);result.setStatus(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY);return result;
            }
        }
        var view=new org.springframework.web.servlet.ModelAndView("configuration/error");
        view.setStatus(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY);view.addObject("detail",error.getMessage());return view;
    }
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public org.springframework.web.servlet.ModelAndView staleConfiguration(org.springframework.web.server.ResponseStatusException error) {
        var view=new org.springframework.web.servlet.ModelAndView("configuration/error");view.setStatus(error.getStatusCode());
        view.addObject("detail",error.getReason()==null?"Configuration is unavailable in this workspace.":error.getReason());return view;
    }
    private final WorkspaceAccess workspaces;private final ObjectForms objects;private final PackageReleases releases;
    private final ConfigurationAccess permissions;private final ConfigurationExamples examples;private final ModelInspector inspector;
    private final com.justjava.justbaf.commands.api.OnceCommands commands;
    public ConfigurationController(WorkspaceAccess workspaces,ObjectForms objects,PackageReleases releases,
                                   ConfigurationAccess permissions,ConfigurationExamples examples,ModelInspector inspector,com.justjava.justbaf.commands.api.OnceCommands commands) {
        this.workspaces=workspaces;this.objects=objects;this.releases=releases;this.permissions=permissions;this.examples=examples;this.inspector=inspector;
        this.commands=commands;
    }
    @GetMapping("/admin/configuration")
    public String home(@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        model.addAttribute("commandKey",UUID.randomUUID());
        if(WorkspaceSession.selected(session)==null) return "redirect:/dashboard";
        scoped(user,session,s -> {
            read(s);model.addAttribute("schemas",objects.schemas(s));model.addAttribute("forms",objects.forms(s));model.addAttribute("drafts",releases.drafts(s));
            model.addAttribute("canWrite",permissions.permits(s,"configuration.write"));return null;
        });return "configuration/home";
    }
    @GetMapping("/admin/configuration/schemas/new")
    public String schemaForm(@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        scoped(user,session,s -> {permissions.require(s,"configuration.write");return null;});
        model.addAttribute("input",Map.of());model.addAttribute("commandKey",UUID.randomUUID());model.addAttribute("fieldCount",6);return "configuration/schema";
    }
    @PostMapping("/admin/configuration/schemas")
    public String schema(@AuthenticationPrincipal OidcUser user,HttpSession session,@RequestParam Map<String,String> input,Model model,HttpServletRequest request) {
        int count=integer(input.getOrDefault("fieldCount","6"),1,50);
        var allowed=new HashSet<>(Set.of("_csrf","commandKey","key","title","fieldCount"));
        for(int i=0;i<count;i++) for(String key:List.of("key","label","type","required","maxLength","minimum","maximum","scale","options")) allowed.add("f"+i+"."+key);
        parameters(request,allowed);
        try {
            var fields=new ArrayList<FieldSpec>();
            for(int i=0;i<count;i++) {
                String prefix="f"+i+".",key=input.getOrDefault(prefix+"key","").strip();if(key.isBlank()) continue;
                String options=input.getOrDefault(prefix+"options","").strip();
                fields.add(new FieldSpec(key,input.get(prefix+"label"),input.get(prefix+"type"),input.containsKey(prefix+"required"),
                        nullableInteger(input.get(prefix+"maxLength")),decimal(input.get(prefix+"minimum")),decimal(input.get(prefix+"maximum")),
                        nullableInteger(input.get(prefix+"scale")),options.isBlank()?List.of():Arrays.stream(options.split(",",-1)).map(String::strip).toList()));
            }
            return "redirect:"+scoped(user,session,s -> commands.execute(s,UUID.fromString(input.getOrDefault("commandKey","")),"configuration.write","schema.create",payload(request),() -> {objects.registerSchema(s,input.get("key"),input.get("title"),fields);return "/admin/configuration";}));
        } catch(IllegalArgumentException ex) {model.addAttribute("error",ex.getMessage());model.addAttribute("input",input);model.addAttribute("fieldCount",count);return "configuration/schema";}
    }
    @GetMapping("/admin/configuration/forms/new")
    public String formDesigner(@RequestParam UUID schema,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        scoped(user,session,s -> {permissions.require(s,"configuration.write");model.addAttribute("schema",objects.schema(s,schema));return null;});
        model.addAttribute("input",Map.of());model.addAttribute("commandKey",UUID.randomUUID());return "configuration/form";
    }
    @PostMapping("/admin/configuration/forms")
    public String form(@RequestParam UUID schemaId,@RequestParam String key,@RequestParam String title,@RequestParam UUID commandKey,
                       @AuthenticationPrincipal OidcUser user,HttpSession session,HttpServletRequest request) {
        return "redirect:"+scoped(user,session,s -> commands.execute(s,commandKey,"configuration.write","form.create",payload(request),() -> {
            var schema=objects.schema(s,schemaId);var fields=new ArrayList<FormField>();
            var allowed=new HashSet<>(Set.of("_csrf","commandKey","schemaId","key","title"));
            for(var field:schema.fields()) {allowed.add("include."+field.key());allowed.add("edit."+field.key());
                if(request.getParameter("include."+field.key())!=null) fields.add(new FormField(field.key(),request.getParameter("edit."+field.key())!=null));}
            parameters(request,allowed);objects.registerForm(s,key,title,schemaId,fields);return "/admin/configuration";
        }));
    }
    @GetMapping("/admin/configuration/packages/new")
    public String packageForm(@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        scoped(user,session,s -> {permissions.require(s,"configuration.write");model.addAttribute("forms",objects.forms(s));return null;});model.addAttribute("input",Map.of());model.addAttribute("commandKey",UUID.randomUUID());return "configuration/package";
    }
    @PostMapping("/admin/configuration/packages")
    public String importPackage(@RequestParam String key,@RequestParam String title,@RequestParam UUID startFormId,@RequestParam UUID commandKey,
                                @RequestParam MultipartFile modelFile,@RequestParam String userTasks,@RequestParam(defaultValue="{}") String serviceTasks,@RequestParam String endOutcomes,
                                @AuthenticationPrincipal OidcUser user,HttpSession session) throws java.io.IOException {
        if(modelFile.isEmpty() || modelFile.getSize()>1_048_576) throw new IllegalArgumentException("Upload a UTF-8 BPMN model up to 1 MiB");
        String xml;
        try {xml=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(modelFile.getBytes())).toString();}
        catch(java.nio.charset.CharacterCodingException ex) {throw new IllegalArgumentException("BPMN must use UTF-8 encoding");}
        var blueprint=new ProcessBlueprint(key,title,xml,startFormId,ConfigurationJson.read(userTasks,new TypeReference<Map<String,UserTaskBinding>>() {}),
                ConfigurationJson.read(serviceTasks,new TypeReference<Map<String,String>>() {}),ConfigurationJson.read(endOutcomes,new TypeReference<Map<String,String>>() {}));
        return "redirect:"+scoped(user,session,s -> commands.execute(s,commandKey,"configuration.write","package.create",ConfigurationJson.write(blueprint),() -> "/admin/configuration/packages/"+releases.create(s,blueprint).id()));
    }
    @PostMapping("/admin/configuration/example")
    public String example(@RequestParam UUID commandKey,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        return "redirect:"+scoped(user,session,s -> commands.execute(s,commandKey,"configuration.write","example.create","expense-example-v1",() -> "/admin/configuration/packages/"+examples.createExpenseDraft(s)));
    }
    @GetMapping("/admin/configuration/packages/{id}")
    public String detail(@PathVariable UUID id,@AuthenticationPrincipal OidcUser user,HttpSession session,Model model) {
        scoped(user,session,s -> {
            var draft=releases.draft(s,id);model.addAttribute("draft",draft);
            model.addAttribute("activities",inspector.inspect(draft.content().originalBpmn().getBytes(StandardCharsets.UTF_8)).activities());
            model.addAttribute("bindings",ConfigurationJson.write(draft.content().userTasks()));
            model.addAttribute("blueprint",ConfigurationJson.write(draft.content()));
            model.addAttribute("modelSource",draft.content().originalBpmn());
            model.addAttribute("serviceBindings",draft.content().serviceTasks());model.addAttribute("endBindings",draft.content().endOutcomes());
            var reviewStart=objects.form(s,draft.content().startFormId());model.addAttribute("startForm",reviewStart);
            model.addAttribute("reviewSchema",objects.schema(s,reviewStart.schemaId()));
            var dependencies=new LinkedHashMap<UUID,FormVersion>();dependencies.put(reviewStart.id(),reviewStart);
            draft.content().userTasks().values().forEach(binding -> dependencies.computeIfAbsent(binding.formId(),formId -> objects.form(s,formId)));
            model.addAttribute("reviewForms",List.copyOf(dependencies.values()));
            model.addAttribute("canEdit",permissions.permits(s,"configuration.write") && draft.maker().equals(s.actorId()) && !Set.of("APPROVED","PUBLISHED").contains(draft.state()));
            model.addAttribute("report",draft.testReport()==null?null:ConfigurationJson.read(draft.testReport(),ScenarioReport.class));
            model.addAttribute("canTest",permissions.permits(s,"release.test") && Set.of("DRAFT","VALIDATED","TESTED").contains(draft.state()));
            model.addAttribute("canRequestReview",permissions.permits(s,"configuration.write") && draft.maker().equals(s.actorId()) && draft.state().equals("TESTED"));
            model.addAttribute("canApprove",permissions.permits(s,"release.approve") && !draft.maker().equals(s.actorId()) && draft.state().equals("REVIEW"));
            model.addAttribute("canPublish",permissions.permits(s,"release.publish") && draft.state().equals("APPROVED"));
            Map<String,Object> sample=new LinkedHashMap<>();var start=objects.form(s,draft.content().startFormId());
            for(var f:objects.schema(s,start.schemaId()).fields()) if(start.fields().stream().anyMatch(ff -> ff.key().equals(f.key()) && ff.editable()))
                    sample.put(f.key(),switch(f.type()) {case "DECIMAL","INTEGER" -> f.minimum()==null?BigDecimal.ONE:f.minimum();case "ENUM" -> f.options().getFirst();case "BOOLEAN" -> true;case "DATE" -> java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString();default -> "Sample "+f.label();});
            model.addAttribute("scenarioFields",ConfigurationJson.write(objects.schema(s,start.schemaId()).fields().stream()
                    .filter(f -> start.fields().stream().anyMatch(ff -> ff.key().equals(f.key()) && ff.editable()))
                    .map(f -> Map.of("key",f.key(),"label",f.label(),"type",f.type(),"options",f.options(),"initial",sample.get(f.key()) instanceof BigDecimal number?number.toPlainString():String.valueOf(sample.get(f.key())))).toList()));
            var scenarios=new ArrayList<ProcessScenario>();
            // A branching model cannot safely be guessed from map order. Only suggest
            // a single-task route whose bound actions/outcomes are explicit.
            if(draft.content().userTasks().size()==1) {
                var entry=draft.content().userTasks().entrySet().iterator().next();
                for(String action:entry.getValue().actions()) {
                    String outcome=switch(action){case "APPROVE" -> "APPROVED";case "REJECT" -> "REJECTED";default -> "COMPLETED";};
                    if(draft.content().endOutcomes().containsValue(outcome)) scenarios.add(new ProcessScenario(action.toLowerCase()+" route",sample,
                            List.of(new ProcessScenario.Step(entry.getKey(),action,Map.of())),outcome));
                }
            }
            model.addAttribute("scenarioGuidance",scenarios.isEmpty()?"This model needs explicitly authored routes. Select the visited task sequence and expected end outcome; no route has been inferred from activity order.":"These are editable single-task suggestions. Check each route against the diagram; passing action and end coverage is still required.");
            model.addAttribute("scenarios",ConfigurationJson.write(scenarios));return null;
        });return "configuration/detail";
    }
    @PostMapping("/admin/configuration/packages/{id}/test")
    public String test(@PathVariable UUID id,@RequestParam long revision,@RequestParam String scenarios,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        scoped(user,session,s -> releases.test(s,id,revision,ConfigurationJson.read(scenarios,new TypeReference<List<ProcessScenario>>() {})));
        return "redirect:/admin/configuration/packages/"+id;
    }
    @PostMapping("/admin/configuration/packages/{id}/approve")
    public String approve(@PathVariable UUID id,@RequestParam long revision,@RequestParam String checksum,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        scoped(user,session,s -> {releases.approve(s,id,revision,checksum);return null;});return "redirect:/admin/configuration/packages/"+id;
    }
    @PostMapping("/admin/configuration/packages/{id}/review")
    public String review(@PathVariable UUID id,@RequestParam long revision,@RequestParam String checksum,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        scoped(user,session,s -> {releases.requestReview(s,id,revision,checksum);return null;});return "redirect:/admin/configuration/packages/"+id;
    }
    @PostMapping("/admin/configuration/packages/{id}/publish")
    public String publish(@PathVariable UUID id,@RequestParam long revision,@RequestParam String checksum,@AuthenticationPrincipal OidcUser user,HttpSession session) {
        scoped(user,session,s -> releases.publish(s,id,revision,checksum));return "redirect:/admin/configuration/packages/"+id;
    }
    private <T> T scoped(OidcUser user,HttpSession session,Function<TenantScope,T> callback) {return workspaces.inScope(WorkspaceSession.identity(user),WorkspaceSession.selected(session),callback);}
    private void read(TenantScope s) {if(!permissions.permits(s,"configuration.read")) throw new org.springframework.security.access.AccessDeniedException("Configuration read is not granted");}
    private static void parameters(HttpServletRequest request,Set<String> allowed) {
        request.getParameterMap().forEach((k,v) -> {if(!allowed.contains(k)||v.length!=1) throw new IllegalArgumentException("Unexpected or duplicate configuration field");});
    }
    private static int integer(String value,int min,int max) {try {int n=Integer.parseInt(value);if(n<min||n>max) throw new IllegalArgumentException("Invalid field count or limit");return n;}catch(NumberFormatException ex){throw new IllegalArgumentException("Use a whole number for limits");}}
    private static Integer nullableInteger(String value) {return value==null||value.isBlank()?null:integer(value,0,4000);}
    private static BigDecimal decimal(String value) {if(value==null||value.isBlank()) return null;if(value.length()>30||!value.matches("-?[0-9]+(?:\\.[0-9]+)?")) throw new IllegalArgumentException("Use an ordinary decimal range");return new BigDecimal(value);}
    private static String payload(HttpServletRequest request) {
        var data=new TreeMap<String,List<String>>();request.getParameterMap().forEach((k,v)->{if(!k.equals("_csrf"))data.put(k,List.of(v));});return ConfigurationJson.write(data);
    }
}
