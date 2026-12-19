package com.justjava.justbaf.web;

import com.justjava.justbaf.OfflineIdentityConfiguration;
import com.justjava.justbaf.config.SecurityConfig;
import com.justjava.justbaf.tenant.api.*;
import com.justjava.justbaf.security.api.*;
import com.justjava.justbaf.objects.api.*;
import com.justjava.justbaf.release.api.*;
import com.justjava.justbaf.repository.api.*;
import com.justjava.justbaf.workflow.api.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

@WebMvcTest({ConfigurationController.class,ConfigurationInspectionController.class,ManagedWorkflowController.class,ConfigurationApi.class})
@Import({SecurityConfig.class,OfflineIdentityConfiguration.class,ProblemHandler.class})
class ConfigurationWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean WorkspaceAccess access;
    @MockitoBean ConfigurationAccess permissions;
    @MockitoBean SecurityDenials denials;
    @MockitoBean ObjectForms objects;
    @MockitoBean PackageReleases releases;
    @MockitoBean ManagedWorkflows workflows;
    @MockitoBean ConfigurationExamples examples;
    @MockitoBean ModelInspector inspector;
    @MockitoBean com.justjava.justbaf.commands.api.OnceCommands commands;
    private final UUID member=UUID.randomUUID(),schemaId=UUID.randomUUID(),formId=UUID.randomUUID(),packageId=UUID.randomUUID(),draftId=UUID.randomUUID(),instanceId=UUID.randomUUID();
    private final TenantScope scope=new TenantScope(UUID.randomUUID(),UUID.randomUUID(),member,UUID.randomUUID());
    private PublishedPackage process;private SchemaVersion schema;private FormVersion form;private PackageDraft draft;
    @BeforeEach @SuppressWarnings("unchecked") void fixture() {
        when(access.inScope(any(),eq(member),any())).thenAnswer(i -> ((Function<TenantScope,?>)i.getArgument(2)).apply(scope));
        when(permissions.permits(eq(scope),anyString())).thenReturn(true);
        schema=new SchemaVersion(schemaId,"travel","Travel claim",1,List.of(
                new FieldSpec("purpose","Purpose","TEXT",true,500,null,null,null,List.of()),
                new FieldSpec("reason","Reason","LONG_TEXT",false,2000,null,null,null,List.of()),
                new FieldSpec("amount","Amount","DECIMAL",true,null,BigDecimal.ONE,null,2,List.of()),
                new FieldSpec("days","Days","INTEGER",false,null,null,null,0,List.of()),
                new FieldSpec("agreed","Confirmed","BOOLEAN",true,null,null,null,null,List.of()),
                new FieldSpec("departure","Departure","DATE",false,null,null,null,null,List.of()),
                new FieldSpec("currency","Currency","ENUM",true,null,null,null,null,List.of("NGN"))));
        form=new FormVersion(formId,"travel","Travel request",1,schemaId,schema.fields().stream().map(f -> new FormField(f.key(),true)).toList());
        var binding=new UserTaskBinding(formId,"AUTHORITY_BASED","expense.approve","amount","currency",List.of("APPROVE","REJECT"),"approved",true);
        var blueprint=new ProcessBlueprint("travel","Travel approval","<definitions/>",formId,Map.of("review",binding),Map.of(),Map.of("end","COMPLETED"));
        process=new PublishedPackage(packageId,"travel","Travel approval",1,"a".repeat(64),"definition-v1",blueprint);
        draft=new PackageDraft(draftId,blueprint,"a".repeat(64),"VALIDATED",0,member,null,null);
        when(objects.schemas(scope)).thenReturn(List.of(schema));when(objects.forms(scope)).thenReturn(List.of(form));
        when(objects.schema(scope,schemaId)).thenReturn(schema);when(objects.form(scope,formId)).thenReturn(form);
        when(releases.drafts(scope)).thenReturn(List.of(draft));when(releases.draft(scope,draftId)).thenReturn(draft);
        when(releases.catalogue(scope)).thenReturn(List.of(process));when(releases.active(scope,"travel")).thenReturn(process);
        when(inspector.inspect(any())).thenReturn(new ModelInspection("b".repeat(64),"travel",List.of(new ModelInspection.Activity("review","userTask","Review travel"))));
        var object=new BusinessObject(UUID.randomUUID(),schemaId,Map.of("purpose","<script>untrusted</script>","amount",new BigDecimal("250.00"),"currency","NGN","agreed",false),0);
        var instance=new WorkflowInstance(instanceId,process,object,"PENDING",List.of(new WorkflowTask("task-1","review","Review travel",member.toString(),binding,true)),List.of());
        when(workflows.instance(scope,instanceId)).thenReturn(instance);when(workflows.instances(scope)).thenReturn(List.of(instance));
    }
    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor user() {
        return oidcLogin().idToken(token -> token.issuer("https://identity.example.invalid"));
    }
    @Test void configurationStudioAndEditorsRenderWithBoundedControls() throws Exception {
        for(String path:List.of("/admin/configuration","/admin/configuration/schemas/new","/admin/configuration/forms/new?schema="+schemaId,"/admin/configuration/packages/new","/admin/configuration/packages/"+draftId))
            mvc.perform(get(path).with(user()).sessionAttr("membershipId",member)).andExpect(status().isOk());
    }
    @Test void inspectorsReviewAndVersionManagementExposeCompleteDependencies() throws Exception {
        when(releases.versions(scope,"travel")).thenReturn(List.of(new ReleaseVersion(process,true)));
        for(String path:List.of("/admin/configuration/schemas/"+schemaId,"/admin/configuration/forms/"+formId,
                "/admin/configuration/packages/"+draftId+"/edit","/admin/configuration/packages/travel/versions"))
            mvc.perform(get(path).with(user()).sessionAttr("membershipId",member)).andExpect(status().isOk());
        mvc.perform(get("/admin/configuration/packages/"+draftId).with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isOk()).andExpect(content().string(containsString("End-event outcomes")))
                .andExpect(content().string(containsString("Service effects"))).andExpect(content().string(containsString("Original BPMN")));
    }
    @Test void failedFormAndScenarioEditorsRetainInput() throws Exception {
        when(commands.execute(any(),any(),any(),any(),any(),any())).thenAnswer(i -> ((java.util.function.Supplier<String>)i.getArgument(5)).get());
        when(objects.registerForm(eq(scope),eq("retry-form"),eq("Keep this title"),eq(schemaId),anyList())).thenThrow(new IllegalArgumentException("Choose fields"));
        mvc.perform(post("/admin/configuration/forms").with(user()).with(csrf()).sessionAttr("membershipId",member)
                        .param("commandKey",UUID.randomUUID().toString()).param("schemaId",schemaId.toString()).param("key","retry-form").param("title","Keep this title"))
                .andExpect(status().isUnprocessableEntity()).andExpect(content().string(containsString("Keep this title")))
                .andExpect(content().string(containsString("Choose fields")));
        mvc.perform(post("/admin/configuration/packages/"+draftId+"/test").with(user()).with(csrf()).sessionAttr("membershipId",member)
                        .param("revision","0").param("scenarios","{broken-scenario"))
                .andExpect(status().isUnprocessableEntity()).andExpect(content().string(containsString("{broken-scenario")));
    }
    @Test void completeOnlyModelGetsCompleteScenarioSuggestions() throws Exception {
        var binding=new UserTaskBinding(formId,"INITIATOR",null,null,null,List.of("COMPLETE"),"finished",false);
        var blueprint=new ProcessBlueprint("travel","Travel completion","<definitions/>",formId,Map.of("review",binding),Map.of(),Map.of("end","COMPLETED"));
        when(releases.draft(scope,draftId)).thenReturn(new PackageDraft(draftId,blueprint,draft.checksum(),"VALIDATED",0,member,null,null));
        mvc.perform(get("/admin/configuration/packages/"+draftId).with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isOk()).andExpect(content().string(containsString("COMPLETE")))
                .andExpect(content().string(containsString("single-task suggestions")));
    }
    @Test void browserStartCarriesDisplayedVersionAndConflictRetainsInput() throws Exception {
        mvc.perform(get("/workspace/services/travel/start").with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"expectedVersion\"")));
        UUID command=UUID.randomUUID();when(workflows.start(eq(scope),eq("travel"),eq(packageId),eq(command),anyMap()))
                .thenThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Service updated; review the current version"));
        mvc.perform(post("/workspace/services/travel/instances").with(user()).with(csrf()).sessionAttr("membershipId",member)
                        .param("commandKey",command.toString()).param("expectedVersion",packageId.toString()).param("data.purpose","Retain my purpose"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Retain my purpose")))
                .andExpect(content().string(containsString("Service updated")));
    }
    @Test void browserDenialUsesSafeHtmlWhileApiKeepsProblemJson() throws Exception {
        when(workflows.instance(scope,instanceId)).thenThrow(new org.springframework.security.access.AccessDeniedException("Removed"));
        mvc.perform(get("/workspace/workflows/"+instanceId).accept("text/html").with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isForbidden()).andExpect(content().contentTypeCompatibleWith("text/html"))
                .andExpect(content().string(containsString("Sign in or choose workspace")));
        mvc.perform(get("/api/v1/process-instances/"+instanceId).accept("application/json").with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
    @Test void completedViewUsesOnlyAuthorizedHistoricalDataFields() throws Exception {
        var expanded=new ArrayList<>(schema.fields());expanded.add(new FieldSpec("reviewNote","Review note","TEXT",false,500,null,null,null,List.of()));
        when(objects.schema(scope,schemaId)).thenReturn(new SchemaVersion(schemaId,schema.key(),schema.title(),schema.version(),expanded));
        var object=new BusinessObject(UUID.randomUUID(),schemaId,Map.of("reviewNote","Approved with conditions"),1);
        when(workflows.instance(scope,instanceId)).thenReturn(new WorkflowInstance(instanceId,process,object,"APPROVED",List.of(),List.of()));
        mvc.perform(get("/workspace/workflows/"+instanceId).with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Approved with conditions")))
                .andExpect(content().string(containsString("Review note"))).andExpect(content().string(not(containsString("data-purpose"))));
    }
    @Test void requestSummariesRenderUniqueReferencesAndPaging() throws Exception {
        var next=UUID.randomUUID();when(workflows.summaries(scope,null,false)).thenReturn(new WorkflowPage(List.of(new WorkflowSummary(instanceId,"Travel approval",1,java.time.Instant.parse("2026-12-18T00:00:00Z"),"PENDING",true)),next));
        mvc.perform(get("/workspace/workflows").with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isOk()).andExpect(content().string(containsString(instanceId.toString())))
                .andExpect(content().string(containsString("Assigned to you"))).andExpect(content().string(containsString("before="+next)));
        verify(workflows,never()).instances(any());
    }
    @Test void staleDecisionShowsLatestDataAndRetainsComments() throws Exception {
        doThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Revision changed"))
                .when(workflows).complete(eq(scope),eq(instanceId),eq("task-1"),eq("APPROVE"),anyString(),eq(0L),any(),anyMap());
        mvc.perform(post("/workspace/workflows/"+instanceId+"/tasks/task-1/complete").with(user()).with(csrf()).sessionAttr("membershipId",member)
                        .param("commandKey",UUID.randomUUID().toString()).param("revision","0").param("action","APPROVE").param("comments","Retain my review"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("latest information is shown")))
                .andExpect(content().string(containsString("Retain my review")));
    }
    @Test void genericFormRendersAllTypesAndEscapesObjectValues() throws Exception {
        mvc.perform(get("/workspace/services/travel/start").with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"data.agreed\"")))
                .andExpect(content().string(containsString("type=\"date\"")));
        mvc.perform(get("/workspace/workflows/"+instanceId).with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isOk()).andExpect(content().string(containsString("&lt;script&gt;")))
                .andExpect(content().string(containsString("Activity timeline")));
        mvc.perform(get("/workspace/workflows").with(user()).sessionAttr("membershipId",member)).andExpect(status().isOk());
    }
    @Test void publishedServiceApiDoesNotExposeConfigurationArtifacts() throws Exception {
        mvc.perform(get("/api/v1/services").with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Travel approval"))
                .andExpect(jsonPath("$[0].content").doesNotExist()).andExpect(jsonPath("$[0].definitionId").doesNotExist());
    }
    @Test void strictApiRejectsUnknownPropertiesAndCsrfIsRequired() throws Exception {
        mvc.perform(post("/api/v1/configuration/schemas").with(user()).sessionAttr("membershipId",member)
                        .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/configuration/schemas").with(user()).with(csrf()).sessionAttr("membershipId",member)
                        .contentType("application/json").content("{\"key\":\"x\",\"title\":\"X\",\"fields\":[],\"tenantId\":\"foreign\"}"))
                .andExpect(status().isUnprocessableEntity());
        verify(objects,never()).registerSchema(any(),any(),any(),any());
    }
    @Test void configurationPermissionIsCheckedOnReads() throws Exception {
        when(permissions.permits(scope,"configuration.read")).thenReturn(false);
        mvc.perform(get("/api/v1/configuration/schemas").with(user()).sessionAttr("membershipId",member))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
}
