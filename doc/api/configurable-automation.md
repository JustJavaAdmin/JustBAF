# Configurable automation interface

UI remediation adds optional API `expectedVersion` on initiation, exact inspectors and browser revision/activation journeys. See [current remediation contracts](ui-remediation-contracts.md) for compatibility, command receipts, pagination and recovery behavior; browser starts always submit the displayed version.

This describes the implemented interface, not the complete future JBAF-API-001 contract. Start with the Configuration Studio at `/admin/configuration` or use the session-authenticated APIs below. All requests resolve the active tenant/organization from the selected, live membership. Supplied tenant IDs, organization IDs and arbitrary runtime variables are not accepted as authority.

## Authentication and response rules

Use the normal Keycloak/OIDC browser session and select a workspace. Mutations require its CSRF token; browser forms include it automatically, and same-origin API clients must send its configured CSRF header. These endpoints do not yet implement bearer-token machine authentication. They use strict JSON with `Content-Type: application/json`; unknown properties are rejected. A revision/checksum is the value most recently returned by GET, not a value to guess. A UUID command key must be retained across a retry and changed for a new logical command.

Errors use the existing Problem Details handler or HTTP error handling: 403 for authorization, non-disclosing 404 for unavailable scoped resources, 409 for stale/conflicting commands and 422 for semantic configuration/input errors. The HTML Configuration Studio renders actionable configuration errors. Session roles, business authority and published package version are separate controls.

## Authoring resources

| Method/path | Permission | Contract/result |
| --- | --- | --- |
| GET `/api/v1/configuration/schemas` | configuration.read | Up to 200 schema versions in current organization. |
| GET `/api/v1/configuration/schemas/{id}` | configuration.read | Exact immutable schema. |
| POST `/api/v1/configuration/schemas` | configuration.write | `{key,title,fields}`; returns 201 and immutable schema, with auto-incremented version per scoped key. |
| GET `/api/v1/configuration/forms` | configuration.read | Up to 200 immutable form versions. |
| GET `/api/v1/configuration/forms/{id}` | configuration.read | Exact form and schema reference. |
| POST `/api/v1/configuration/forms` | configuration.write | `{key,title,schemaId,fields:[{key,editable}]}`; returns 201. |
| GET `/api/v1/configuration/packages` | configuration.read | Up to 100 package drafts. |
| GET `/api/v1/configuration/packages/{id}` | configuration.read | Content, state, checksum, revision, maker/reviewer and scenario report. |
| POST `/api/v1/configuration/packages` | configuration.write | ProcessBlueprint below; secure validation/preparation before saving VALIDATED; returns 201. |
| PUT `/api/v1/configuration/packages/{id}` | configuration.write and maker | `{revision,blueprint}`; edit invalidates prior test/review and resets VALIDATED. Approved/published content cannot be revised. |
| POST `/api/v1/configuration/packages/{id}/tests` | release.test | `{revision,scenarios}`; returns ScenarioReport and increments revision. |
| POST `/api/v1/configuration/packages/{id}/review` | configuration.write and maker | `{revision,checksum}`; TESTED → REVIEW; returns 204. |
| POST `/api/v1/configuration/packages/{id}/approval` | release.approve, independent reviewer | `{revision,checksum}`; REVIEW → APPROVED; returns 204. |
| POST `/api/v1/configuration/packages/{id}/publication` | release.publish | `{revision,checksum}`; deploy and activate; returns immutable published package. Same published draft/checksum can be retried. |
| POST `/api/v1/configuration/versions/{id}/activation` | release.publish | Activate a scoped existing published version for new starts; returns 204. Running instances remain unchanged. |

FieldSpec properties: `key`, `label`, `type`, `required`, optional `maxLength`, `minimum`, `maximum`, `scale`, `options`. Supported types are TEXT, LONG_TEXT, DECIMAL, INTEGER, BOOLEAN, DATE and ENUM. There are at most 50 fields; keys cannot use framework/system identifiers. Decimal precision is at most 19 and scale 0–4. Enum choices are explicit, unique and bounded. Forms select unique paths from the same immutable schema version. No expression, arbitrary URL, Java class or custom HTML is accepted.

## ProcessBlueprint

```json
{
  "key": "configured-expense",
  "title": "Configured expense approval",
  "originalBpmn": "<UTF-8 BPMN XML content>",
  "startFormId": "<registered start-form UUID>",
  "userTasks": {
    "approveExpense": {
      "formId": "<registered review-form UUID>",
      "assignment": "AUTHORITY_BASED",
      "authorityAction": "expense.approve",
      "amountField": "amount",
      "currencyField": "currency",
      "actions": ["APPROVE", "REJECT"],
      "outcomeVariable": "approved",
      "preventSelfApproval": true
    }
  },
  "serviceTasks": {"notifyRequester": "notification.enqueue"},
  "endOutcomes": {"approvedEnd": "APPROVED", "rejectedEnd": "REJECTED"}
}
```

UUID/XML placeholders above describe the contract; use real registered IDs and model content. The Studio's **Create example draft** action registers a complete working example without approval or publication. The import screen accepts the BPMN file and binding maps separately. All user/service/end IDs must exactly match the model, all forms must use the start schema version, and every required schema field must be writable on the start form.

AUTHORITY_BASED tasks require typed amount/currency paths, independent current authority and APPROVE/REJECT actions. INITIATOR tasks allow COMPLETE only. Each task owns a distinct safe boolean routing variable. Every end has an explicit business outcome. Conditions can reference only those declared boolean variables. The current managed profile rejects loops, parallel execution, subprocesses, messages/timers and external-write capabilities; these constructs remain planned work, not best-effort execution.

## Scenario report and isolation

```json
{
  "revision": 0,
  "scenarios": [
    {"name":"Approve","startData":{"purpose":"Travel","amount":"25000.00","currency":"NGN"},
     "steps":[{"activityId":"approveExpense","action":"APPROVE","fields":{}}],"expectedOutcome":"APPROVED"},
    {"name":"Reject","startData":{"purpose":"Travel","amount":"25000.00","currency":"NGN"},
     "steps":[{"activityId":"approveExpense","action":"REJECT","fields":{}}],"expectedOutcome":"REJECTED"}
  ]
}
```

Submit 1–20 synthetic cases, each with at most 100 ordered task steps. Every task action and every end must be reached by a passing case. The engine's actual end binding determines the expected outcome. Local capabilities are simulated; engine deployments/history are rolled back in a separate transaction. Failed tests remain visible in the draft report and cannot approve/publish a package. Tests are not evidence of real integration/provider effects or an independent business UAT.

## Execution resources

| Method/path | Contract/result |
| --- | --- |
| GET `/api/v1/services` | Published service summaries available to members with service.initiate. No raw manifest or engine definition is exposed. |
| GET `/api/v1/process-instances` | Up to 100 participant-visible instances. Field values are filtered to authorized current/historical forms. |
| GET `/api/v1/process-instances/{id}` | Service summary, version-pinned object view, outcome, actionable tasks/allowed actions and immutable decision timeline. |
| POST `/api/v1/process-instances` | `{packageKey,commandKey,values}`; returns 201, Location and `{id}`. Values are validated against the active start form. Retry resolves its original pinned form/version. |
| POST `/api/v1/process-instances/{id}/completion` | `{taskId,action,comments,expectedRevision,commandKey,values}`; current assignment/authority/form checks precede one atomic completion; returns 204. |

Business fields in `values` must be authorized editable form keys. Hidden/read-only fields are rejected even if the supplied value is unchanged. A rejection requires a reason. Idempotency replay rechecks current access and authority; changed-payload reuse conflicts. Actor names, authority grant/limit/amount/currency and object revision are recorded with the committed action. Notification enqueue is recorded as a pending durable request, not a delivered message.

See ADR-002 for implementation limits and the comprehensive plan for remaining API/schema, role-administration, lifecycle, pagination, worker, integration and production gates.
