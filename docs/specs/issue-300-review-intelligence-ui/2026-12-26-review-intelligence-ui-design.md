# Review Intelligence UI — Design Spec

**Issue:** casehubio/devtown#300
**Epic:** Review Intelligence UI — mosaic components, push protocol
**Depends on:** #299 (Declarative Review Intelligence) — work complete on branch,
awaiting landing. Platform classes (`JudgmentProjection`, `DecisionSignal`,
`ReflexEvaluator`, `CbrSimilarityScorer`) exist in library JARs (agency-core,
neocortex-cbr-algorithms, platform-intent-normaliser). Devtown-side wiring
(`ApprovalGateConfig`, `RoutingExplanationService`) exists on the current branch.
**Decisions:** `.notes/specs/issue-300-review-intelligence-ui/decisions.md` (D1–D9)

## 1. Architecture Overview

The Review Intelligence UI wires devtown's backend intelligence (from #299) to mosaic
domain components within the existing Review Workbench. Four layers:

### 1.1 Backend Push Infrastructure

Add `casehub-pages-push-runtime` and `casehub-pages-push-store-jdbc` as Maven
dependencies in `app/pom.xml`. The JDBC EventStore activates automatically via CDI
displacement over `InMemoryEventStore` (`@DefaultBean`), using devtown's existing
DataSource. Push tables (`push_topic_seq`, `push_events`) are managed via Flyway
migration for consistency with devtown's existing schema management.

A new `PushBroadcastObserver` CDI bean observes the same domain events that
`GovernanceEventBridge` observes today, and broadcasts them to resource-oriented
push topics (§3) via `EventBroadcaster`.

### 1.2 REST Endpoints

Existing devtown REST endpoints are reshaped where needed to match mosaic component
data contracts (D3). New endpoints:

- `/api/devtown/reviews/{caseId}/approval-gate` — approval gate quorum state via
  `ApprovalGateConfig` and `JudgmentProjection` (D6)
- `/api/devtown/reviews/{caseId}/audit-trail` — ledger entries with Merkle verification
- `/api/devtown/reviews/{caseId}/diff/{filePath}` — GitHub API passthrough with
  server-side parsing via existing `GitHubPrDiffClient` (D7)

### 1.3 Frontend Data Layer

`datasets.ts` migrates 4 WebSocket-triggered datasets to push protocol consumers (D5).
Migration is per-dataset — each event type moves atomically from `GovernanceEventBridge`
to `PushBroadcastObserver`. After all 9 observer methods (8 unique topics) migrate,
`GovernanceEventBridge` is deleted.

Each mosaic component uses `DataSourceMixin` for initial REST fetch and
`EventStreamController` for push topic subscriptions (live updates).

### 1.4 Frontend Composition

`intelligence-pane.ts` becomes a thin dispatcher that hosts the appropriate mosaic
web component for each `nodeType` (D1, D9):

| nodeType | Mosaic component(s) |
|----------|-------------------|
| `human-gate` | `<agency-approval-gate>` |
| `dispatch` | `<agency-routing-rationale>` + `<agency-trust-score-panel>` |
| `case-header` | `<agency-routing-rationale>` + `<agency-trust-score-panel>` |
| `findings` | Stays inline (no mosaic equivalent — follow-up issue to be filed) |
| `lifecycle` | Stays inline (single-event detail view) |
| `diff` | `<pages-document-diff>` (new nodeType) |

`review-spine.ts` is unchanged. `spine-node-strategy.ts` gains one new nodeType
(`diff` — file-level diff nodes under each case). `review.ts` continues to use
`loadSite()` with TypeScript DSL. The 8-tab site structure is unchanged.

---

## 2. Push Protocol Integration

### 2.1 Backend Setup

**Maven dependencies** (app/pom.xml):
```xml
<dependency>
    <groupId>io.casehub</groupId>
    <artifactId>casehub-pages-push-runtime</artifactId>
</dependency>
<dependency>
    <groupId>io.casehub</groupId>
    <artifactId>casehub-pages-push-store-jdbc</artifactId>
</dependency>
```

`PushProducers` (from push-runtime) provides `@ApplicationScoped` CDI beans:
`TopicRegistry`, `EventStore` (JDBC displaces InMemory), `EventBroadcaster`.

**Schema management:** Add a Flyway migration (V3001) creating `push_topic_seq` and
`push_events` tables matching the schema from `JdbcEventStore.initSchema()`. Disable
auto-create via `casehub.pages.push.auto-create-schema=false` to prevent dual schema
ownership. This keeps push tables versioned and auditable alongside devtown's existing
Flyway-managed schema.

**WebSocket endpoint** in `application.properties`:
```properties
casehub.pages.push.websocket-path=/api/push/events
casehub.pages.push.max-events-per-topic=10000
casehub.pages.push.auto-create-schema=false
```

### 2.2 PushBroadcastObserver

A new `@ApplicationScoped` CDI bean in `app/src/main/java/.../app/push/`.
Maps all 9 CDI event types from `GovernanceEventBridge` to push topics:

```java
@ApplicationScoped
public class PushBroadcastObserver {

    @Inject EventBroadcaster broadcaster;

    void onCaseLifecycle(@ObservesAsync CaseLifecycleEvent event) {
        broadcaster.broadcast(
            "reviews." + event.caseId() + ".status",
            toPayload(event));
    }

    void onWorkItemLifecycle(@ObservesAsync WorkItemLifecycleEvent event) {
        broadcaster.broadcast("governance.queue", toPayload(event));
    }

    void onCommitmentDeclined(@ObservesAsync CommitmentDeclinedEvent event) {
        broadcaster.broadcast("governance.commitments", toPayload(event));
    }

    void onCommitmentExpired(@ObservesAsync CommitmentExpiredEvent event) {
        broadcaster.broadcast("governance.commitments", toPayload(event));
    }

    void onTrustScoreUpdated(@ObservesAsync TrustScoreActorUpdatedEvent event) {
        broadcaster.broadcast(
            "trust." + event.actorId() + ".score",
            toPayload(event));
    }

    void onSlaBreach(@ObservesAsync SlaBreachEvent event) {
        broadcaster.broadcast("governance.sla", toPayload(event));
    }

    void onPlanItemStateChanged(@ObservesAsync PlanItemStateChangedEvent event) {
        broadcaster.broadcast("governance.queue", toPayload(event));
    }

    void onCaseContextUpdated(@ObservesAsync CaseContextUpdatedEvent event) {
        broadcaster.broadcast(
            "reviews." + event.caseId() + ".status",
            toPayload(event));
    }

    void onMergeQueueState(@ObservesAsync MergeQueueStateEvent event) {
        broadcaster.broadcast("governance.queue", toPayload(event));
    }
}
```

Each method maps one CDI event type to one push topic. `toPayload()` serializes
to the JSON shape the consuming mosaic component expects.

**CDI event types used** (all existing — no new events needed for the bridge):

| CDI Event | Package | WS topic (current) | Push topic (new) |
|-----------|---------|--------------------|--------------------|
| `CaseLifecycleEvent` | `io.casehub.engine.common.spi.event` | `case.state` | `reviews.{caseId}.status` |
| `WorkItemLifecycleEvent` | `io.casehub.work.api` | `workitem.lifecycle` | `governance.queue` |
| `CommitmentDeclinedEvent` | `io.casehub.qhorus.api.message` | `commitment.lifecycle` | `governance.commitments` |
| `CommitmentExpiredEvent` | `io.casehub.qhorus.api.message` | `commitment.lifecycle` | `governance.commitments` |
| `TrustScoreActorUpdatedEvent` | `io.casehub.ledger.core.event` | `trust.update` | `trust.{actorId}.score` |
| `SlaBreachEvent` | `io.casehub.work.runtime.event` | `sla.breach` | `governance.sla` |
| `PlanItemStateChangedEvent` | `io.casehub.engine.common.spi.event` | `planitem.state` | `governance.queue` |
| `CaseContextUpdatedEvent` | `io.casehub.engine.common.spi.event` | `context.update` | `reviews.{caseId}.status` |
| `MergeQueueStateEvent` | `io.casehub.devtown.app.governance` | `queue.state` | `governance.queue` |

### 2.3 GovernanceEventBridge Migration

`GovernanceEventBridge` has 9 `@ObservesAsync` methods broadcasting 8 unique WebSocket
topics. `datasets.ts` has 4 datasets bound via `triggerUrl`/`triggerFilter`:

| Dataset | triggerFilter events | Push topic replacement |
|---------|---------------------|----------------------|
| `queue-status` | case.state, planitem.state, workitem.lifecycle | `governance.queue`, `reviews.*.status` |
| `plan-items` | planitem.state | `governance.queue` |
| `goal-status` | planitem.state, context.update | `governance.queue`, `reviews.*.status` |
| `case-context` | context.update | `reviews.{caseId}.status` |

**Events not consumed by datasets.ts:** `commitment.lifecycle` (2 events),
`trust.update`, `sla.breach`, `queue.state`. These are still valuable for push
subscribers (mosaic components will consume `trust.{actorId}.score` and
`governance.sla`). They are included in `PushBroadcastObserver` from the start —
no consumers need migration, they simply become available as push topics.

**Migration order:** Migrate one dataset at a time:
1. Add push topic subscription in the dataset definition (using `createWebSocketSource`)
2. Remove `triggerUrl`/`triggerFilter` WebSocket binding from that dataset
3. Remove the corresponding `@ObservesAsync` method from `GovernanceEventBridge`

After all methods are removed, delete `GovernanceEventBridge` entirely.

---

## 3. Push Topic Taxonomy

Resource-oriented hierarchy mirroring REST resources (D8):

| Topic | Payload | CDI Publisher |
|-------|---------|--------------|
| `reviews.{caseId}.status` | Review lifecycle state | `CaseLifecycleEvent`, `CaseContextUpdatedEvent` |
| `reviews.{caseId}.approval` | Approval gate update | New: fire from `ApprovalGateConfig` when quorum changes |
| `trust.{actorId}.score` | Trust score change | `TrustScoreActorUpdatedEvent` |
| `governance.queue` | Queue/plan item changes | `WorkItemLifecycleEvent`, `PlanItemStateChangedEvent`, `MergeQueueStateEvent` |
| `governance.commitments` | Commitment lifecycle | `CommitmentDeclinedEvent`, `CommitmentExpiredEvent` |
| `governance.sla` | SLA breach alerts | `SlaBreachEvent` |

**New CDI event needed:** `reviews.{caseId}.approval` requires a CDI event fired
when the approval gate state changes (a vote is cast, quorum is reached, escalation
triggers). `ApprovalGateConfig` currently uses `JudgmentTarget` in
`PrReviewCaseDefinition` — the engine fires judgment events, but devtown needs to
observe them and broadcast to the push topic. This may require subscribing to
engine-level judgment CDI events or adding a local event in devtown's approval flow.

**Wildcard subscriptions:**
- `reviews.{caseId}.*` — all events for one review (workbench detail view)
- `trust.*.*` — all trust changes (trust tab)
- `governance.*` — all governance events (operations tab)

**Subscription lifecycle:** TopicRegistry tracks sessions. WebSocket close removes
all subscriptions for that session. JDBC EventStore replay handles reconnection.

---

## 4. Component Wiring

### 4.1 Approval Gate — `<agency-approval-gate>`

**Backend:** New endpoint at `/api/devtown/reviews/{caseId}/approval-gate`.
Queries `ApprovalGateConfig` for the quorum policy (maps `RiskLevel` →
`JudgmentAgreementPolicy`: Threshold/Majority/Unanimous) and the engine's
`JudgmentProjection` for current vote state. Returns:

```json
{
  "caseId": "...",
  "quorumPolicy": { "required": 3, "total": 5, "type": "MAJORITY" },
  "voters": [
    { "actorId": "...", "decision": "APPROVED", "timestamp": "...", "capability": "security" },
    { "actorId": "...", "decision": "PENDING", "timestamp": null, "capability": "architecture" }
  ],
  "outcome": "IN_PROGRESS",
  "escalationStatus": null,
  "slaDeadline": "2026-12-27T12:00:00Z"
}
```

**Frontend:** `<agency-approval-gate endpoint="/api/devtown/reviews/${caseId}/approval-gate">`
in `intelligence-pane.ts` for `human-gate` nodeType. Push subscription:
`reviews.{caseId}.approval` for live vote updates.

### 4.2 Routing Rationale — `<agency-routing-rationale>`

**Backend:** `RoutingExplanationService` currently stores `DecisionSignal` records
(sealed interface: `RoutingDecision`, `CbrRetrieval`, `TrustAssessment`) in an
in-memory `ConcurrentHashMap` subscribed to an `EventStreamBus<DecisionSignal>`.
The current endpoint returns `{caseId, summary, signalCount}` — insufficient for
the mosaic component.

**Work required:** Rebuild `RoutingExplanationResource` to return the full signal
data shaped for `agency-routing-rationale`:

```json
{
  "caseId": "...",
  "selected": {
    "actorId": "...",
    "score": 0.87,
    "phase": "TRUSTED",
    "capabilities": ["security", "java"]
  },
  "alternatives": [
    { "actorId": "...", "score": 0.72, "phase": "CALIBRATING", "reason": "lower trust score" }
  ],
  "signals": [
    { "type": "CbrRetrieval", "summary": "3 similar past PRs found, best match 0.91" },
    { "type": "TrustAssessment", "summary": "Security capability trust: 0.89 (threshold 0.70)" }
  ],
  "textSummary": "Selected reviewer-bot-1 based on security expertise (trust 0.87)..."
}
```

The `selected` and `alternatives` data comes from `RoutingDecision` signals.
The `textSummary` is generated by `DecisionSignalSummariser` (exists in
`casehub-agency-core` JAR). The in-memory signal store is acceptable for now —
signals are captured during the review lifecycle and are available as long as
the case is active.

**Frontend:** Used in both `dispatch` and `case-header` nodeTypes.
Push subscription: `reviews.{caseId}.status` (routing decisions are part of review
lifecycle — no separate routing topic needed since the data refreshes on any
review state change).

### 4.3 Trust Visibility — `<agency-trust-score-panel>`, `<agency-trust-workbench>`, `<agency-trust-feedback-display>`

**Backend:** Existing endpoints already serve the right data:
- `/api/devtown/trust/{actorId}` → `TrustScoreResponse` (global + per-capability + per-dimension)
- `/api/devtown/trust/{actorId}/trend` → `List<TrustTrendPoint>` (time-series for sparkline)
- `/api/devtown/trust/{actorId}/routing-history/{entryId}` → `RoutingDecisionDetail`
  (before/after trust delta for feedback display)

Verify these match mosaic component contracts; reshape if needed.

**Frontend:**
- `<agency-trust-score-panel>` in `dispatch` and `case-header` nodeTypes
- `<agency-trust-workbench>` in the Trust tab (composite: score-panel + routing-rationale + feedback)
- `<agency-trust-feedback-display>` within trust-workbench detail view
- Push subscription: `trust.{actorId}.score`

### 4.4 Review Metrics — `<agency-kpi-metric-row>`, `<agency-sla-indicator>`

**Backend:** Existing endpoints:
- `/api/devtown/governance/queue-status` → active reviews, counts by status
- `/api/devtown/governance/system-health` → fleet size, avg trust, open commitments
- `/api/devtown/governance/merge-queue/metrics` → throughput, failure rate, wait times
- `/api/devtown/governance/sla-comparison` → configured vs calibrated SLA
- `/api/devtown/governance/problems` → SLA breaches, stalled cases

Verify shapes match kpi-metric-row's card grid contract and sla-indicator's
countdown/breach state contract.

**Frontend:** In the Operations tab (kpi-metric-row for metrics dashboard) and
Review Workbench header area (sla-indicator for active review SLA countdown).
Push subscription: `governance.queue`, `governance.sla`.

### 4.5 Audit Trail — `<agency-audit-trail-viewer>`

**Backend:** Devtown writes to the platform ledger via `MergeDecisionLedgerEntry`
and `ContributorOutcomeLedgerEntry` (both JOINED subclasses of `CaseLedgerEntry`).

New endpoint at `/api/devtown/reviews/{caseId}/audit-trail`. Must query both
the base `LedgerEntryRepository.findBySubjectId(caseId)` AND the JOINED subclass
entries separately — following the existing pattern in `CodeReviewComplianceService`
where `findBySubjectId()` does not return JOINED subclasses:

```java
var baseEntries = ledgerRepo.findBySubjectId(caseId, tenantId);
var mergeDecisions = mergeDecisionRepo.findByCaseId(caseId);
var contributorOutcomes = contributorOutcomeRepo.findByCaseId(caseId);
// merge all, sort by timestamp, verify chain
```

Returns:
```json
{
  "caseId": "...",
  "entries": [
    {
      "id": "...",
      "type": "MERGE_DECISION",
      "actorId": "...",
      "timestamp": "...",
      "payload": { ... },
      "merkleProof": { "hash": "...", "path": [...] }
    }
  ],
  "chainVerified": true
}
```

**Frontend:** `<agency-audit-trail-viewer>` in the **Compliance tab** alongside
existing compliance evidence display. NOT in the `lifecycle` nodeType — clicking
a single timeline event should show that event's detail, not the full audit chain.
The `lifecycle` nodeType keeps its existing single-event inline rendering.

### 4.6 Code Diff — `<pages-document-diff>`

**Backend:** New endpoint at `/api/devtown/reviews/{caseId}/diff/{filePath}`.
Delegates to the existing `GitHubPrDiffClient` (implements `PrDiffService`) for
the PR file list — this class already calls `GitHubPullRequestApi.listPullRequestFiles()`
with full authentication via `GitHubAuthHeadersFactory`.

Implementation:
1. Look up PR number from caseId via `PrReviewCaseTracker`
2. Call `PrDiffService.getDiff(owner, repo, prNumber)` for the file list (already cached
   by `GitHubPrDiffClient`)
3. Find the requested file in the `PrDiff.files()` list
4. Fetch before/after content via `GitHubRepoApi.getContents(owner, repo, filePath, ref)`
   for `base_sha` and `head_sha`
5. Return:

```json
{
  "path": "src/main/java/Foo.java",
  "status": "modified",
  "before": "... file content ...",
  "after": "... file content ...",
  "additions": 12,
  "deletions": 3
}
```

**Caching:** Use Caffeine (already a devtown dependency) for:
- PR file list: keyed by `caseId`, invalidated when `GitHubWebhookResource` receives
  a `synchronize` event (fires on both regular and force pushes — force-push detection
  via `before`/`after` SHA comparison is not needed since any push invalidates the diff)
- File content at SHA: keyed by `sha:filePath`, cache indefinitely (content at a
  specific SHA is immutable)

**Frontend:** Add a `diff` nodeType to `spine-node-strategy.ts`. When a user views
a case, the spine shows changed files as child nodes under the case. Clicking a file
node emits `review:selected` with `nodeType: 'diff'` and `filePath` in the data.
`intelligence-pane.ts` mounts `<pages-document-diff>` for `diff` nodeType, passing
the file content from the endpoint.

### 4.7 Workbench Layout Composition

No layout migration (D4). The existing site structure stays:

**Review Workbench tab** (existing `pr-cases-workbench`):
- Left: `review-spine.ts` — case list + timeline navigation + diff file nodes (new)
- Right: `intelligence-pane.ts` — now hosts mosaic components per nodeType (D9)

**Trust tab:** Replace current content with `<agency-trust-workbench>` (composite
component: score-panel + routing list + feedback display).

**Compliance tab:** Add `<agency-audit-trail-viewer>` alongside existing compliance
evidence display.

**Operations tab:** Add `<agency-kpi-metric-row>` and `<agency-sla-indicator>` for
real-time metrics dashboard.

Other tabs (Merge Queue, Reviewers, Contributors, System) are out of scope for
this epic — they can adopt mosaic components in future epics.

---

## 5. Implementation Sequence

Reordered from the original to validate push design before migrating datasets (R1-16):

### Batch 1: Push Protocol Infrastructure (M)

1. Add Maven dependencies (push-runtime, push-store-jdbc)
2. Add Flyway migration V3001 for push tables
3. Configure WebSocket endpoint path, disable auto-create
4. Create PushBroadcastObserver with all 9 CDI event observer methods
5. Integration test: fire CDI event → JDBC persist → subscribe → replay → receive

### Batch 2: Core Intelligence Panels (M)

1. Rebuild routing explanation endpoint to return full signal data
2. Add approval gate endpoint (ApprovalGateConfig + JudgmentProjection)
3. Refactor intelligence-pane.ts to host mosaic components per nodeType
4. Wire approval-gate, routing-rationale, trust-score-panel with endpoints + push topics
5. Integration test: select case → mosaic components render with live data
6. This batch validates push topic design end-to-end before dataset migration

### Batch 3: Dataset Migration (S)

1. Migrate queue-status dataset to push protocol
2. Migrate plan-items dataset
3. Migrate goal-status dataset
4. Migrate case-context dataset
5. Remove all @ObservesAsync methods from GovernanceEventBridge, delete the class
6. Behavioral test: fire each CDI event → verify push subscriber receives update

### Batch 4: Supporting Panels (S)

1. Add audit trail endpoint (ledger entries with JOINED subclass queries + Merkle verification)
2. Wire audit-trail-viewer in Compliance tab
3. Wire kpi-metric-row and sla-indicator in Operations tab
4. Wire trust-workbench in Trust tab

### Batch 5: Code Diff (S)

1. Add diff endpoint using existing GitHubPrDiffClient + GitHubRepoApi content fetch
2. Add Caffeine caching for file lists and content
3. Add `diff` nodeType to spine-node-strategy.ts
4. Wire pages-document-diff component in intelligence-pane
5. Integration test: view PR diff with word-level highlighting

---

## 6. Testing Strategy

**Unit tests:**
- PushBroadcastObserver: fire each of 9 CDI events → verify correct topic + payload shape
- Endpoint DTOs: verify JSON serialization matches mosaic component contracts
- Audit trail: verify JOINED subclass entries are included in query results
- Diff endpoint: mock GitHubPrDiffClient, verify before/after content assembly and caching

**Integration tests:**
- Push protocol round-trip: broadcast → JDBC persist → subscribe → replay → receive
- Each mosaic component: endpoint returns data → component renders (Quinoa dev mode)
- Dataset migration: for each migrated dataset, fire originating CDI event → verify
  push subscriber receives update (behavioral test, not just compilation check)
- GovernanceEventBridge removal: fire all 9 CDI events → verify all push topics receive
  messages → verify no WebSocket references remain in datasets.ts

**E2E verification:**
- Review Workbench: select case → intelligence panels show routing rationale, trust scores,
  approval gate status with live updates
- Diff viewer: select file → word-level diff with minimap renders
- Operations tab: KPI metrics and SLA indicators update in real time
- Compliance tab: audit trail viewer shows ledger entries with Merkle verification

---

## 7. What This Epic Does NOT Do

- Migrate site definition from TypeScript DSL to YAML (D4 — explicitly rejected)
- Replace review-spine (D9 — augment, not replace). spine-node-strategy.ts IS changed
  (new `diff` nodeType) but the spine pattern and existing nodeTypes are preserved
- Wire `<agency-similarity-panel>` — scoped to Epic 5 (#302), not Epic 3
- Retire PrReviewCaseTracker's TrackedEvent buffer (future cleanup)
- Add mosaic components to Merge Queue, Reviewers, Contributors, or System tabs
  (future epics #301, #302)
- Implement JDBC/Redis EventStore — JDBC is adopted, not implemented (it already exists)
- Build coordinate-based grid layout — the existing split-workbench composition is
  sufficient. The roadmap item "Workbench layout — pages grid layout system" is
  satisfied by using the pages layout primitives (`split-workbench`, `hostPanel`) that
  the existing site already employs. Full coordinate-based grid composition is deferred
  to a follow-up issue if the workbench outgrows the current split layout.
- Create a mosaic component for `findings` nodeType — `findings` stays inline. Follow-up
  issue to be filed if the dual data-fetching pattern (DataSourceMixin for mosaic
  nodeTypes, `_cachedFetch()` for findings) becomes a maintenance burden.

---

## References

- `review-spine.ts`, `intelligence-pane.ts`, `spine-node-strategy.ts` — issue-216
  workbench implementation
- `datasets.ts` — existing data source definitions with WebSocket triggers
- `GovernanceEventBridge.java` — existing CDI observer (9 methods, 8 topics) for WebSocket events
- `DevtownReviewApi.java`, `DevtownTrustApi.java`, `DevtownGovernanceApi.java`,
  `DevtownComplianceApi.java` — existing REST endpoints
- `RoutingExplanationResource.java`, `RoutingExplanationService.java` — in-memory
  DecisionSignal capture via EventStreamBus, returns {caseId, summary, signalCount}
- `ApprovalGateConfig.java` — maps RiskLevel → JudgmentAgreementPolicy (devtown review module)
- `JudgmentProjection` — approval gate quorum projection (casehub-agency-core JAR)
- `DecisionSignal` — sealed interface: RoutingDecision, CbrRetrieval, TrustAssessment
  (casehub-agency-core JAR)
- `DecisionSignalSummariser` — text summary generation (casehub-agency-core JAR)
- `GitHubPrDiffClient.java` — existing PrDiffService implementation with authenticated
  GitHubPullRequestApi
- `GitHubAuthHeadersFactory.java` — GitHub App / PAT auth for outbound API calls
- `CodeReviewComplianceService.java` — JOINED subclass query pattern for ledger entries
- `MergeDecisionLedgerEntry`, `ContributorOutcomeLedgerEntry` — devtown JOINED ledger entries
- `LedgerEntryRepository` — platform ledger SPI
- `casehub-pages-push-runtime` — push protocol CDI producers
- `casehub-pages-push-store-jdbc` — JDBC EventStore (JdbcEventStore, push_topic_seq + push_events)
- `casehub-mosaic` consumer guide — component data contracts, DataSourceMixin,
  EventStreamController, PushController
- `casehub-pages` consumer guide — layout primitives, push protocol, document-diff
- `docs/plans/2026-12-25-platform-adoption-roadmap.md` — Epic 3 scope
- `parent/docs/audit/2026-12-25-devtown-audit.md` §3.4 — mosaic/pages capability mapping
