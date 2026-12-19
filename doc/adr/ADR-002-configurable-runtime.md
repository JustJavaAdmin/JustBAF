# ADR-002: configurable information, packages and managed execution

Date: 18 December 2026. Status: selected; automated verification is recorded in the validation register. This extends ADR-001's initial fixed expense slice; the original reference remains supported while configurable processes use the new modules.

## Boundaries

`objects::api` owns immutable scalar schema/form versions, validated JSONB business objects, optimistic patches, immutable revisions and object participant access. `repository::api` owns secure model inspection and deterministic preparation. `release::api` owns package drafts, synthetic test evidence, independent approval, immutable versions and activation. `workflow::api` owns application commands and read models over Flowable execution. Public interfaces and Modulith verification enforce the boundaries. Physical Maven extraction is still pending; the existing modular application remains one deployable.

Schemas support TEXT, LONG_TEXT, DECIMAL, INTEGER, BOOLEAN, DATE and ENUM. A form explicitly selects visible/editable fields from an exact schema version. Runtime submissions reject unknown, hidden and read-only fields, normalize decimal values without binary floating-point conversion and validate required/range/enum/date/length/precision rules on the server. Current workflow read models filter fields to the initiator's start form and the participant's current/historical forms. Object updates append revisions; process completion does not delete the object. Relationships, calculated fields, drafts, lookups and schema migration require later work.

## Model and execution profile

The managed executable profile is intentionally bounded: one process, one start, at least one end, acyclic start/end/user/service/exclusive-gateway routing, at most 200 flow nodes and 20 ends. User tasks bind INITIATOR/COMPLETE or independent AUTHORITY_BASED approval/rejection. Service tasks currently allow only `notification.enqueue`, a local durable enqueue operation. Every end binds an explicit APPROVED, REJECTED or COMPLETED business outcome. Every condition references a distinct declared boolean task output. Parallel/subprocess/multi-instance/loop/message/timer/DMN/external-write execution remains disabled until corresponding implementation and tests exist.

Preparation preserves original UTF-8 model content and adds only approved hooks: `justBafTaskListener`, `justBafActivityDelegate` and `justBafEndListener`. Published versions store the prepared XML and `managed-v2` preparation version. The checksum covers the blueprint, deterministic prepared checksum and preparation algorithm version. Original models cannot supply their own listeners, delegates, scripts, executable namespaces or unrestricted expressions. XML external resolution remains disabled.

The end listener records the bound end outcome; a last task action cannot substitute for it. This matters when a rejected request is incorrectly routed to an approval end or when non-approval tasks occur after approval. Sandbox tests compare actual end outcomes and require passing coverage for every configured task action and every end event.

## Governance and transactions

The implemented package path is VALIDATED → TESTED → REVIEW → APPROVED → PUBLISHED. Draft editing resets state to VALIDATED, removes test evidence and invalidates review. A maker explicitly submits passing evidence for review; a different currently authorized member approves its exact checksum. Approved content is immutable. Publication rechecks approval authority, deploys the exact prepared definition, persists its immutable manifest and activates it in one verified local transaction. Rolling back that transaction retains neither partial deployment nor a changed active pointer. Activation can return new starts to a prior approved version; existing instances remain pinned.

Synthetic scenarios execute in a separate, rollback-only transaction, with trusted sandbox variables and no real capability effects. A failed engine command cannot mark the authoring transaction rollback-only or retain test deployments/history. Tests cover routes/forms/actions/end outcomes, not real approver authority or provider guarantees; separate security and runtime tests remain mandatory. Authoring resources must be committed before running scenarios, as they are through the separate HTTP operations.

Scoped permissions are stored separately from business approval authority: configuration.read, configuration.write, release.test, release.approve, release.publish and service.initiate. Production has no automatic permission grants. The local fixture gives Alice/Bruno maker/test/publisher privileges and Helen/Fatima independent-review privileges solely to exercise the flow. Both groups can initiate services; finance authority remains a separate grant.

Starts and task completions take the existing tenant authorization guard, recheck live scope/authority and use command identity/hash protection. Business objects, revisions, task evidence and outbox events participate in the same transaction as Flowable. Actor names and authority decisions are captured in immutable action evidence. Notification enqueue does not assert provider delivery. External effects, durable invocation/correlation, compensation and separate worker processes remain the R2 boundary.

## Interface and rollout

Configuration Studio provides schema field controls, immutable form selection, bounded BPMN upload, typed binding JSON, scenario editing/results and review/publication actions. It is not yet the planned visual BPMN viewer, mapping designer or drag-and-drop form editor. Dynamic runtime forms, service catalogue, participant requests and decision timelines use the same shared accessible/responsive components; visual/manual accessibility qualification remains required.

The `/api/v1/configuration/*`, `/api/v1/services` and `/api/v1/process-instances*` endpoints use the same application services. They are session/OIDC authenticated and CSRF protected. Strict JSON rejects unknown fields; tenant/organization scope comes from verified session membership. Employee service responses are summaries, not raw manifests or engine definitions. Machine bearer-token/API-key clients are not yet implemented.

Flyway V4 is additive to the original three migrations. The production runtime grant script includes the new tables without granting schema ownership or immutable-content mutation. The full production readiness gate, external Designer export/licensing verification, general role administration and the 134-story scope remain in force.
