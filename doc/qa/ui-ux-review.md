# JustBAF application UI/UX and reliability review

**Historical review snapshot.** Current implementation and acceptance status are tracked in the [UI/UX closure register](ui-ux-closure-register.md), which supersedes this review's original open-status statements. Findings are preserved for traceability. Full interactive sign-off remains pending as recorded there.

Reviewed: 18 December 2026. Scope: the implemented application after the audit explorer increment, including six platform migrations. This is a review of the current application, not a claim that the full implementation plan has been delivered.

## Review conclusion

**The application has a coherent visual and technical foundation, but cannot yet receive an unqualified sign-off for intuitive, polished, efficient and reliable end-to-end use.** The implemented transaction/security behavior passes the automated gate. Several source-confirmed usability defects and workflow gaps remain, and authenticated browser, visual, keyboard and assistive-technology acceptance could not be completed.

The most urgent issues are white text on white secondary controls, a mismatch between the package version displayed on a request form and the version selected on submission, inadequate business context in the independent-review screen, and inconsistent browser recovery after authorization or concurrency failures. The original expense reference and configurable services also form two separate navigation systems that look like one product.

No application behavior was changed during this review. Findings below are open. No story or production gate is closed by this report.

## Evidence and limits

| Method | Evidence obtained | What it does not establish |
| --- | --- | --- |
| Source review | All 21 HTML templates, shared styles and schema-designer JavaScript; mapped controllers, APIs, permissions, generic workflow read/start/complete behavior and related tests. | Actual browser layout, interaction timing or user comprehension. |
| Fresh full verification | `./mvnw.cmd -B -ntp -Ppostgres-it verify`: BUILD SUCCESS at **14:04:04 Africa/Lagos**, 18 December 2026; elapsed **2 minutes 27 seconds**; **45 fast + 35 PostgreSQL tests = 80**, zero failures/errors/skips. Reports: `target/surefire-reports` and `target/failsafe-reports`. | Full UI journey coverage, visual correctness, load capacity, production security qualification or real identity-provider lifecycle acceptance. |
| Anonymous local HTTP | Landing, both shared CSS files and schema JavaScript returned 200. Dashboard, both catalogue/request areas, configuration, authority, audit and audit API returned 302 to authentication. OIDC authorization returned 302 with PKCE S256. Restrictive CSP and `no-store` cache headers were present on landing. | Authenticated page usability, successful sign-in/logout, password-change experience or authorization at every individual browser interaction. |
| Static contrast calculation | White on primary teal: **4.79:1**; muted text on white: **6.01:1**; white on white: **1:1**; orange focus outline against navy: **2.66:1**. Values shown rounded; classifications use the underlying values. | Computed browser styles for every interaction state, forced colors, user styles or complete WCAG conformance. |
| Browser access attempt | Browser host reported unavailable; native browser selection timed out awaiting app approval. No authenticated browser review or screenshot inspection was completed. | Desktop/mobile visual approval, keyboard/screen-reader approval or observed pixel-level overflow. |

The HTTP checks were single sequential local samples: landing 71 ms; static assets 16–20 ms; protected redirects 4–7 ms; OIDC redirect 22 ms. These are availability observations, **not application throughput, authenticated page latency, a percentile benchmark or an SLA**. No customer data, live financial action or production permission was changed to conduct this review.

Accessibility criteria were checked against W3C's [contrast guidance](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum), [error identification guidance](https://www.w3.org/WAI/WCAG22/Understanding/error-identification) and [labels/instructions guidance](https://www.w3.org/WAI/WCAG22/Understanding/labels-or-instructions). Normal text generally needs 4.5:1 contrast; detecting errors must identify the erroneous item in text. This report is not a WCAG certification.

## Implemented-feature coverage

“Reviewed” below means source plus the stated automated evidence, not an authenticated manual browser pass.

| Feature / journey | Current UI or interface | Assessment |
| --- | --- | --- |
| Public entry | `/`, sign-in CTA and shared branding | Clear starting point; stylesheet and anonymous page respond correctly. Identity journey remains unverified interactively. |
| Authentication/logout | OIDC/PKCE, local Keycloak first-login password change, POST logout | Good technical foundation; branding, expired-session recovery, logout and deep-link continuation need browser acceptance. UX-16. |
| Workspace selection | `/dashboard`, POST `/workspace/select`, tenant/organization label | Explicit scoped choice and useful no-membership state. Header still offers workspace destinations before selection; no active-page indication. UX-05/17. |
| Original expense catalogue/start | `/workspace/catalogue`, `/workspace/expenses/new` | Clear purpose/amount form, instructions, cancel, confirmation text and validation. Its relationship to managed services is confusing. UX-05. |
| Original expense requests/review | `/workspace/requests`, request detail and decision | Purpose, amount and submitted time make list entries identifiable; independent decisions are enforced. Stale/denied actions need coherent HTML recovery. UX-04/05/11. |
| Managed service discovery | `/workspace/services` | Published service cards and empty state exist. No services and no initiation permission produce the same empty list; users cannot distinguish the cause. UX-18. |
| Managed initiation | Service start and seven scalar field controls | Labels, required controls, numeric steps/ranges, cancel and retained input on handled validation are present. Displayed-version consistency needs correction. UX-02/11/14. |
| Managed requests/tasks | `/workspace/workflows` | Participant scope is enforced; rows lack request-specific summary/reference/date and personal actionability. UX-06/15. |
| Managed task decisions/timeline | Process detail, live authority check and immutable history | Strong atomicity/replay evidence. Recovery, action selection persistence, historical form choice and readable status language need work. UX-04/10/18/19. |
| Scalar schema authoring | Structured editor, seven types, constraints and add-field JavaScript | Useful foundation. Large repetitive form, technical types and irrelevant constraints need progressive disclosure; no full preview. UX-07/08/11. |
| Form authoring | Exact schema version and visible/editable field selectors | Core controls exist; errors leave the editor, and registered versions have no full inspector/preview. UX-08/10. |
| Model import/bindings | BPMN upload plus user/service/end JSON | Secure bounded profile is explicit. This is an expert import interface rather than a guided configuration experience. UX-07. |
| Scenario verification | JSON scenarios, result report and checksum | Engine sandbox/coverage behavior is tested; generated defaults are approval-specific and may not match another supported process. UX-09/10/14. |
| Independent review/publication | State/permission-dependent review and publish controls | Backend maker/checker and immutable publication are tested. Review screen does not expose the complete business interpretation. UX-03/04. |
| Draft revision / previous-version activation | Implemented session API operations | No equivalent browser management journey was found. These implemented functions are API-only. UX-08. |
| Direct authority administration | `/admin/authority`, grants/revocation and scoped APIs | Separate permission, reasons, decimals, validity and revisions are enforced. Contrast, effective-state clarity, traceability and large-register access need work. UX-01/12/14. |
| Business audit | `/admin/audit`, exact filters, UTC range and older-event cursor | Correct scoped bounded reader with escaped metadata and recoverable filter errors. Search remains technical; clear-filter contrast is defective. UX-01/13. |
| Other session APIs | Configuration, service, instance, authority and audit endpoints | Existing strict JSON/CSRF/scope tests provide functional evidence. API availability does not establish equivalent browser coverage. UX-08. |
| Notification enqueue | Approved local capability and durable outbox request | UI correctly says queued rather than delivered. A delivery center/provider is not implemented and is not being judged as a broken implemented screen. |

## Findings and required corrections

Priorities: **P1** blocks broad user/business acceptance; **P2** should be addressed before general rollout; **P3** improves consistency and operational ease. “Source-confirmed” identifies deterministic code/contract evidence. “Risk” identifies behavior requiring measurement or interactive validation. There are **4 P1, 13 P2 and 2 P3 findings**.

### UX-01 — P1 — Secondary controls can be invisible on white cards

**Source-confirmed.** [Shared CSS](../../src/main/resources/static/css/justbaf.css), lines 119–127, defines `.button-quiet` as transparent with white text and a translucent white border. [Authority](../../src/main/resources/templates/authority/home.html) uses it for “Revoke authority” inside a white card; [audit](../../src/main/resources/templates/audit/home.html) uses it for “Clear filters” inside a white card. The default text/background contrast there is 1:1. Hovering does not fix a white translucent background over white. This style is appropriate for the dark header but is reused on a light surface.

Use a light-surface secondary/destructive variant for these controls, scope inverse styling to the header and test default/hover/focus/disabled states. Acceptance: both labels and boundaries are visible on their actual surfaces, normal text meets the relevant contrast threshold and keyboard focus remains visible.

### UX-02 — P1 — A request can submit against a different package version from the one shown

**Source-confirmed contract mismatch; publication race not exercised in a live browser.** [ManagedWorkflowController](../../src/main/java/com/justjava/justbaf/web/ManagedWorkflowController.java) renders the currently active package; [start template](../../src/main/resources/templates/managed/start.html) displays its version and states submission uses that version. The form posts a command key and field values, without the displayed package identity. [ConfiguredWorkflows.start](../../src/main/java/com/justjava/justbaf/workflow/application/ConfiguredWorkflows.java) resolves the active version again for a new command.

If v2 becomes active while a v1 form is open, compatible values may silently start v2; incompatible values may fail against a form the user never saw. Already-running instances remain pinned correctly; this finding concerns the form-to-start boundary.

Carry and validate the expected published version. Prefer a controlled refresh/review response if activation changed, or an explicitly authorized exact-version start policy. Acceptance: open v1, activate v2, submit v1; the application must either start the explicitly reviewed permitted version or clearly request review of v2, retaining input where safe. Idempotent replay must preserve the original pinned result.

### UX-03 — P1 — Independent reviewers do not receive a complete reviewable package

**Source-confirmed.** [ConfigurationController.detail](../../src/main/java/com/justjava/justbaf/web/ConfigurationController.java), lines 106–123, supplies activity inventory and user-task JSON as `bindings`. [Package review](../../src/main/resources/templates/configuration/detail.html) shows these, checksum and test results. It does not provide a readable BPMN diagram/source, start-form/schema field inspection, service-task mapping or end-outcome mapping. Those are material parts of the published behavior.

Expose a complete read-only review bundle: model and routes, all bindings/end semantics, exact schema/form versions with readable previews, capabilities and evidence limitations. Present approval authority and next state clearly. Acceptance: an independent reviewer can understand an imported package's start data, editable review data, service effects and end outcomes using the application before approving its checksum.

### UX-04 — P1 — Browser failures do not consistently support recovery

**Source-confirmed.** [ProblemHandler](../../src/main/java/com/justjava/justbaf/web/ProblemHandler.java), lines 52–69, returns response-body ProblemDetail for controller access denials and uncaught invalid arguments. Managed and legacy task controllers catch selected validation failures but do not provide their own stale-conflict/permission-revocation recovery. A browser can leave its workflow for JSON or a generic error response. No consistent application-level HTML session/CSRF/conflict recovery experience is present.

Keep JSON contracts for APIs and render safe HTML recovery for browser routes, with a reference/correlation identifier and explicit reload, workspace selection or sign-in action. Preserve harmless input when authorized, never expose records after access is lost, and never automatically replay a decision. Acceptance: revoked authority, membership loss, expired session/CSRF, stale revision and a concurrent completion each produce a comprehensible safe next step.

### UX-05 — P2 — Navigation splits the original and configurable request experiences

**Source-confirmed.** [Shared header](../../src/main/resources/templates/fragments/layout.html), lines 12–13: brand goes to `/workspace/catalogue`, Services to `/workspace/services`, and Requests & tasks to `/workspace/workflows`. The original `/workspace/requests` list is not in global navigation. Thus the brand and Services lead to different catalogues, and original expenses disappear from the global request destination. Once managed services exist, the managed empty-state reference link no longer appears.

Use one primary service/work destination or explicit, persistent reference-area navigation. Acceptance: an original expense and a configurable request can both be found without remembering URLs; clicking the brand has an unsurprising documented destination.

### UX-06 — P2 — Managed request rows are difficult to distinguish and prioritize

**Source-confirmed.** [Managed list](../../src/main/resources/templates/managed/instances.html), lines 3–5, displays process title, version, outcome and active-task count. Two requests for the same service can look identical. It lacks request-specific summary/reference, submitted time and a “Your action required” signal. Lists stop at 100 without a retrieval path for older managed requests.

Introduce a scoped summary read model with an appropriate request label, reference/time and personal actionability; separate “My tasks” and “My requests” filters and add bounded pagination. Acceptance: distinguish several same-service requests, identify one's pending actions and retrieve the 101st record without opening every detail page.

### UX-07 — P2 — Configuration is an expert JSON workflow

**Source-confirmed.** [Import](../../src/main/resources/templates/configuration/package.html) requires manually written binding JSON and immutable form UUIDs. Scenario editing also uses raw JSON. Schema constraints for different types appear together, and field rows have no remove/reorder mechanism beyond clearing keys. These controls work as developer tooling but impose significant memory and syntax burdens on consultants.

Provide structured activity/form/capability/outcome selectors and contextual validation, keeping expert JSON as an optional advanced mode. Explain technical enum names. Acceptance: configure the supported reference process using meaningful labels and selectors, with mistakes attached to the relevant activity/field and no manual UUID transcription.

### UX-08 — P2 — Several implemented operations have no browser journey

**Source-confirmed.** [Configuration API](../../src/main/java/com/justjava/justbaf/web/ConfigurationApi.java) implements package revision and previous-version activation. No equivalent controller/template action was found. Registered schema/form cards expose title/count/UUID rather than complete read-only definitions or preview. This prevents claiming that the UI covers every implemented feature.

Add scoped inspectors, draft revision and authorized version activation/history, with running-version implications explained. Acceptance: a permitted user can inspect exact dependencies, revise an editable package and restore a previous version for new starts through the UI; prohibited states and roles remain blocked.

### UX-09 — P2 — Default scenarios assume approval rather than the imported process

**Source-confirmed.** [ConfigurationController](../../src/main/java/com/justjava/justbaf/web/ConfigurationController.java), lines 116–123, generates APPROVE/REJECT scenarios, APPROVED/REJECTED outcomes, a fixed sample date and every task key in map order. The supported profile also permits INITIATOR/COMPLETE, COMPLETED outcomes and routes that do not visit every task. The screen tells users to adjust examples, but its initial suggestion can still be invalid or misleading.

Generate only model-aware templates or explicitly mark unsupported automatic generation and guide construction. Acceptance: valid COMPLETE-only, branched and multi-task supported models receive appropriate scenario guidance; no suggestion pretends to prove a route it does not represent.

### UX-10 — P2 — Validation recovery and input retention vary by feature

**Source-confirmed.** Schema and managed start forms retain some invalid input; authority grant and audit filters also support recovery. Form registration, package import and scenario errors instead use a generic configuration error page and lose entered context. Managed completion retains comments/values for handled validation but does not restore the selected action. Authority revocation errors render an empty input map, losing the reason.

Preserve the original editor and safe values, associate errors with controls, retain the selected action/reason, and clearly explain when a file must be selected again. Consider explicit saved drafts where loss would be costly. Acceptance: invalid enum selection, rejected import, bad scenario and missing rejection reason can be corrected without reconstructing unrelated input.

### UX-11 — P2 — Accessibility semantics and focus need completion

**Source-confirmed gaps; actual assistive-technology behavior unverified.** [Dynamic fields](../../src/main/resources/templates/fragments/dynamic-fields.html), lines 4–5, use a `label for` pointing to a `div` for read-only data; that is not a labelable control. Generic dynamic errors have no per-control `aria-invalid`/error association. Many error responses lack focus management or linked summaries. General select focus relies on browser defaults, except the authority-specific selector. The authored orange focus outline has only 2.66:1 contrast against navy, warranting a dark-surface focus-state check.

Use semantic read-only label/value groups, associated help/errors, linked/focused error summaries, complete focus styling and consistent field labels. Acceptance requires keyboard-only and screen-reader tests across all seven types, errors, details disclosures and pagination, plus verified focus contrast and 200%/400% zoom behavior. Source markup alone does not establish a complete WCAG failure/pass inventory.

### UX-12 — P2 — Authority records are hard to interpret and manage at scale

**Source-confirmed.** [Authority screen](../../src/main/resources/templates/authority/home.html) displays stored ACTIVE/REVOKED status, although ACTIVE may be future-effective, expired or held by an inactive member. It explains this distinction in prose but does not show effective status per record. Cards omit readable grant IDs and stored creation/revocation reasons/actors/times. A revoked record is therefore difficult to correlate with its audit resource. Grant and member lists are capped at 200 without search/paging. Timestamp/action/currency entry remains manual.

Show stored versus effective state, readable identity and change evidence; add member/action/currency selection and searchable pagination. Acceptance: locate an older grant, identify why it is unusable, see the revocation reason/actor/time, correlate its audit event and select a member outside the initial 200.

### UX-13 — P3 — Audit retrieval is correct but still technical

**Source-confirmed.** [Audit screen](../../src/main/resources/templates/audit/home.html) requires exact event codes, actor/correlation UUIDs and full UTC instants. Resource identifiers are plain text; there is no permission-aware drill-down or copy helper. Current actor names are correctly described as current directory labels, not historical identity snapshots.

Keep exact advanced filters but add friendly action/member choices, date-range presets, copy/reference controls and safe resource links where an authorized route exists. Acceptance: an administrator can find a colleague's recent authority change without first knowing a UUID or event code. Preserve current scoped keyset semantics and clear UTC behavior.

### UX-14 — P2 — Long operations and repeated submission lack consistent feedback

**Source-confirmed omissions; duplicate-click behavior not browser-tested.** Scenario tests are synchronous, and there is no general pending/disabled/accessible progress treatment. Workflow commands have strong idempotency, but accepted schema/form/example/grant creations can create separate versions or records on repeated requests. POST/redirect/GET does not address every duplicate-click or retry case.

Provide an accessible pending state, prevent accidental repeated submission after native validation succeeds and use server command identities for creation where retries should represent one intention. Acceptance: simulated slow response, double activation and lost response produce clear progress and one intended result; cancellation/retry must never weaken authorization or publish incompletely tested content.

### UX-15 — P2 — List rendering and navigation add avoidable database work

**Source-confirmed query structure; latency/capacity risk not benchmarked.** [ConfiguredWorkflows.instances](../../src/main/java/com/justjava/justbaf/workflow/application/ConfiguredWorkflows.java), lines 93–98, calls the full `instance` read for every row, including engine tasks/history, object and form lookups. [ProblemHandler](../../src/main/java/com/justjava/justbaf/web/ProblemHandler.java), lines 34/40/46, opens separate scoped transactions for three navigation flags on requests that use the advice, in addition to the actual operation. A bounded 100-row list can still be expensive.

Use a purpose-built scoped summary query/projection, batch necessary engine state and resolve navigation permissions together without stale authorization caching. Acceptance: measure query counts and authenticated latency with 1/25/100 rows and realistic histories, and demonstrate permission revocation still applies. No slowness under load is claimed from source inspection alone.

### UX-16 — P2 — Authentication discards deep-link context

**Source-confirmed redirect policy; full identity journey unverified.** [SecurityConfig](../../src/main/java/com/justjava/justbaf/config/SecurityConfig.java) forces successful login to `/dashboard` with `defaultSuccessUrl(..., true)`. A user following a task link after session expiry does not automatically return to that task. First-login password change, logout and error branding remain external Keycloak experiences and have not received interactive acceptance.

Preserve a safe intended destination through sign-in and workspace reauthorization, and provide helpful session-expiry messaging without replaying mutations. Acceptance: open an authorized task while signed out, sign in, select/revalidate its workspace and reach the intended safe page; foreign-workspace links must still fail safely.

### UX-17 — P2 — Responsive and location cues require browser qualification

**Source-confirmed CSS risk; no observed pixel-level overflow claim.** [Scope CSS](../../src/main/resources/static/css/scope.css) gives the workspace label full width/order at 1024 px, but [base CSS](../../src/main/resources/static/css/justbaf.css) only enables header flex wrapping at 767 px. The 768–1024 px band therefore deserves particular scrutiny. The header has up to six links, brand, scope and sign-out. No `aria-current` or selected navigation state is present.

Align the header breakpoints, show current location, and test long tenant/organization names, long service titles, dense forms and open disclosures. Acceptance: no lost controls or unintended horizontal scrolling at 320/375/768/1024/1440 px and 200%/400% zoom, with visible keyboard focus and sensible reading order. Do not close this issue from CSS inspection alone.

### UX-18 — P3 — Business language and feedback need refinement

**Source-confirmed.** Status/action codes such as PENDING, VALIDATED, APPROVE and REJECT appear directly, and the same green badge style is used for different outcomes. Published-service empty state conflates no publication with no initiation permission. User pages foreground package revisions/pinning and notification implementation details, while helpful owner/current-step or success confirmation is limited. UTC and Boolean read-only values are machine-like in several places.

Use consistent human-readable labels with text/icon distinctions, role-specific empty states and clear success/next-step messages. Keep technical identities in details where needed. Acceptance: employees understand whether they must act, who/what is next and what was committed without reading engine/configuration terminology; meaning must not depend on color alone.

### UX-19 — P2 — Completed managed requests may use the wrong read-only form

**Source-confirmed.** [ManagedWorkflowController.detailModel](../../src/main/java/com/justjava/justbaf/web/ManagedWorkflowController.java) selects the start form whenever the viewer has no actionable task. The workflow API correctly filters visible data to the viewer's start/current/historical forms, but the browser then renders only the start-form fields. A reviewer whose completed task form included an additional allowed field can lose that field in the completed detail view, even when the API still returns the authorized value. Start-only fields outside that viewer's visibility may appear as empty labels instead.

Choose a participant-appropriate historical/read-only presentation without expanding access. Acceptance: a reviewer with a distinct task form can inspect their allowed completed data; hidden fields remain hidden, and the initiator retains the correct start view.

## Remediation sequence and sign-off gates

1. **Correct the P1 defects first:** light-surface controls, displayed-version consistency, complete independent-review information and safe browser failure recovery. Add targeted regression evidence for each.
2. **Unify the main work journeys:** navigation, distinguishable request summaries, personal task prioritization, historical detail presentation and preserved editor input.
3. **Complete the administration experience:** browser access to implemented revision/activation functions, structured configuration, model-aware scenarios, searchable authority records and more approachable audit filters.
4. **Qualify accessibility and efficiency:** semantic errors/read-only content, visible focus, responsive/zoom tests, pending states, duplicate-command behavior, summary queries and measured authenticated page performance.
5. **Perform authenticated role-based acceptance:** requester/maker, independent reviewer, authority/audit manager, user without the relevant permission, revoked member and a second tenant. Use only synthetic fixtures for destructive/financial-looking test actions.

Required acceptance journeys include first sign-in/password change and logout; workspace switching; original and managed submit/approve/reject; invalid values for every scalar type; rejection reason; stale and duplicated decisions; publication while a form is open; author/test/review/publish with independent actors; revise/reactivate via browser; grant/overlap/revoke/expiry; audit filtering/paging; and permission/session loss during each applicable operation. Verify success, empty, invalid, conflict, denied and loading states—not only happy paths.

Cross-browser target: current supported Chrome, Edge and Firefox; Safari/iOS if included in the deployment audience. Verify keyboard-only use, an appropriate screen reader, reduced motion, 200%/400% zoom, long content and narrow screens. Record screenshots, viewport/browser versions, actual observations and issue IDs. Establish a product-approved authenticated latency/concurrency budget, then test with realistic list/history sizes and report the environment and distribution rather than using the anonymous local timings above.

Until those checks pass, the defensible assessment is: **functional core verified at test scale; UI foundations consistent; UX/accessibility and visual/operational acceptance still require corrections and direct user-journey evidence.**
