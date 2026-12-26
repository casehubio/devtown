# Review Intelligence UI — Design Spec

**Issue:** casehubio/devtown#300
**Epic:** Review Intelligence UI — mosaic components, grid layout, push protocol
**Depends on:** #299 (Declarative Review Intelligence) — complete
**Decisions:** `.notes/specs/issue-300-review-intelligence-ui/decisions.md` (D1–D9)

## 1. Architecture Overview

The Review Intelligence UI wires devtown's backend intelligence (from #299) to mosaic
domain components within the existing Review Workbench. Four layers:

### 1.1 Backend Push Infrastructure

Add `casehub-pages-push-runtime` and `casehub-pages-push-store-jdbc` as Maven
dependencies in `app/pom.xml`. The JDBC EventStore activates automatically via CDI
displacement over `InMemoryEventStore` (`@DefaultBean`), using devtown's existing
DataSource. Schema auto-creates (`push_topic_seq`, `push_events` tables).

A new `PushBroadcastObserver` CDI bean observes the same domain events that
`GovernanceEventBridge` observes today, and broadcasts them to resource-oriented
push topics (§3) via `EventBroadcaster`.

### 1.2 REST Endpoints

Existing devtown REST endpoints are reshaped where needed to match mosaic component
data contracts (D3). New endpoints:

- `/api/devtown/reviews/{caseId}/approval-gate` — JudgmentProjection quorum state (D6)
- `/api/devtown/reviews/{caseId}/diff/{filePath}` — GitHub API passthrough with
  server-side parsing (D7)

Each endpoint returns the exact DTO shape its mosaic component expects.

### 1.3 Frontend Data Layer

`datasets.ts` migrates 4 WebSocket-triggered datasets to push protocol consumers (D5).
Migration is per-dataset — each event type moves atomically from `GovernanceEventBridge`
to `PushBroadcastObserver`. After all 8 event types migrate, `GovernanceEventBridge`
is deleted.

Each mosaic component uses `DataSourceMixin` for initial REST fetch and
`EventStreamController` for push topic subscriptions (live updates).

### 1.4 Frontend Composition

`intelligence-pane.ts` becomes a thin dispatcher that hosts the appropriate mosaic
web component for each `nodeType` (D1, D9):

| nodeType | Mosaic component(s) |
|----------|-------------------|
| `human-gate` | `<agency-approval-gate>` |
| `dispatch` | `<agency-routing-rationale>` + `<agency-trust-score-panel>` |
| `case-header` | `<agency-routing-rationale>` + `<agency-similarity-panel>` + `<agency-trust-score-panel>` |
| `findings` | Stays inline (no mosaic equivalent) |
| `lifecycle` | `<agency-audit-trail-viewer>` |

The existing `review-spine.ts`, `spine-node-strategy.ts`, and 8-tab site structure
are unchanged. `review.ts` continues to use `loadSite()` with TypeScript DSL.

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

**WebSocket endpoint:** `casehub-pages-push-runtime` provides a WebSocket endpoint
that handles LISTEN/UNLISTEN requests from clients, with ack correlation and replay
semantics. Configure the endpoint path in `application.properties`:

```properties
casehub.pages.push.websocket-path=/api/push/events
casehub.pages.push.max-events-per-topic=10000
```

### 2.2 PushBroadcastObserver

A new `@ApplicationScoped` CDI bean in `app/src/main/java/.../app/push/`:

```java
@ApplicationScoped
public class PushBroadcastObserver {

    @Inject EventBroadcaster broadcaster;

    void onCaseStateChanged(@Observes CaseStateChanged event) {
        broadcaster.broadcast(
            "reviews." + event.caseId() + ".status",
            toPayload(event));
    }

    void onApprovalUpdated(@Observes ApprovalUpdated event) {
        broadcaster.broadcast(
            "reviews." + event.caseId() + ".approval",
            toPayload(event));
    }

    void onTrustScoreChanged(@Observes TrustScoreChanged event) {
        broadcaster.broadcast(
            "trust." + event.actorId() + ".score",
            toPayload(event));
    }

    void onGovernanceMetricsChanged(@Observes GovernanceMetricsChanged event) {
        broadcaster.broadcast("governance.metrics", toPayload(event));
    }

    void onQueuePositionChanged(@Observes QueuePositionChanged event) {
        broadcaster.broadcast("governance.queue", toPayload(event));
    }
}
```

Each method maps one CDI event type to one push topic. `toPayload()` serializes
to the JSON shape the consuming mosaic component expects.

### 2.3 GovernanceEventBridge Migration

`GovernanceEventBridge` currently broadcasts 8 CDI event types over WebSocket.
`datasets.ts` has 4 datasets bound to this WebSocket via `triggerUrl`/`triggerFilter`:

| Dataset | triggerFilter events | Push topic replacement |
|---------|---------------------|----------------------|
| `queue-status` | case.state, planitem.state, workitem.lifecycle | governance.metrics, governance.queue |
| `plan-items` | planitem.state | governance.queue |
| `goal-status` | planitem.state, context.update | governance.metrics |
| `case-context` | context.update | reviews.{caseId}.status |

Migration order: migrate one dataset at a time. For each:
1. Add push topic subscription in the dataset definition (using `createWebSocketSource`)
2. Remove `triggerUrl`/`triggerFilter` WebSocket binding from that dataset
3. Remove the corresponding event type(s) from `GovernanceEventBridge`

After all datasets migrate, delete `GovernanceEventBridge` entirely.

---

## 3. Push Topic Taxonomy

Resource-oriented hierarchy mirroring REST resources (D8):

| Topic | Payload | Publisher |
|-------|---------|-----------|
| `reviews.{caseId}.status` | Review lifecycle state (status, timestamps, current phase) | CaseStateChanged |
| `reviews.{caseId}.approval` | Approval gate update (quorum progress, latest vote) | ApprovalUpdated |
| `reviews.{caseId}.routing` | Routing decision update (selected reviewer, scores) | RoutingDecisionMade |
| `trust.{actorId}.score` | Trust score change (global, per-capability deltas) | TrustScoreChanged |
| `governance.metrics` | Aggregate metrics (queue depth, active reviews, SLA breaches) | GovernanceMetricsChanged |
| `governance.queue` | Merge queue position changes | QueuePositionChanged |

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
Queries `JudgmentProjection` (#299) and returns:

```json
{
  "caseId": "...",
  "quorumPolicy": { "required": 3, "total": 5, "type": "M_OF_N" },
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

**Backend:** Existing endpoint at `/api/v1/reviews/{caseId}/routing-explanation`
reshaped to return:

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

Existing `RoutingExplanationResource` already queries `DecisionSignalStore` and
`DecisionNarrativePipeline`. Reshaping the response DTO to match the component
contract is the work here.

**Frontend:** Used in both `dispatch` and `case-header` nodeTypes.
Push subscription: `reviews.{caseId}.routing`.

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

These are aggregate metrics — verify shapes match kpi-metric-row's card grid contract
and sla-indicator's countdown/breach state contract.

**Frontend:** In the Operations tab (kpi-metric-row for metrics dashboard) and
Review Workbench header area (sla-indicator for active review SLA countdown).
Push subscription: `governance.metrics`.

### 4.5 Audit Trail — `<agency-audit-trail-viewer>`

**Backend:** Devtown writes to the platform ledger via `MergeDecisionLedgerEntry`,
`ContributorOutcomeLedgerEntry`, and `ContributorOutcomeLedgerWriter`. The existing
`DevtownComplianceApi` at `/api/devtown/compliance/code-review/{caseId}` surfaces
compliance evidence.

New or reshaped endpoint needed: `/api/devtown/reviews/{caseId}/audit-trail` returning
ledger entries shaped for `audit-trail-viewer`:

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

Queries `LedgerEntryRepository.findBySubjectId(caseId)` and enriches with Merkle
verification via the ledger's hash chain.

**Frontend:** `<agency-audit-trail-viewer>` in `lifecycle` nodeType.
No push subscription needed — audit trail is append-only and viewed retrospectively.

### 4.6 Code Diff — `<pages-document-diff>`

**Backend:** New endpoint at `/api/devtown/reviews/{caseId}/diff/{filePath}`.

Implementation:
1. Look up PR number from caseId
2. Call GitHub API: `GET /repos/{owner}/{repo}/pulls/{pull_number}/files` (cached per caseId)
3. Find the requested file in the response
4. Fetch before content: `GET /repos/{owner}/{repo}/contents/{filePath}?ref={base_sha}`
5. Fetch after content: `GET /repos/{owner}/{repo}/contents/{filePath}?ref={head_sha}`
6. Return:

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

**Caching strategy:**
- PR file list: cache per caseId, invalidate on force-push webhook
- File content at SHA: cache indefinitely (immutable)

**Frontend:** Add a `diff` nodeType to `spine-node-strategy.ts`. When a user views
a case, the spine shows changed files as child nodes under the case. Clicking a file
node emits `review:selected` with `nodeType: 'diff'` and `filePath` in the data.
`intelligence-pane.ts` mounts `<pages-document-diff>` for `diff` nodeType, passing
the file content from the endpoint. The file list is a spine concern (navigation),
the diff is a detail pane concern (rendering).

### 4.7 Real-Time Updates — Push Protocol Wiring

Covered in §2. Each mosaic component subscribes to its relevant push topic via
`EventStreamController`. The component's `DataSourceMixin` handles initial REST fetch;
`EventStreamController` handles subsequent live updates.

Frontend setup (per component):
```typescript
const pushSource = createWebSocketSource({
  url: '/api/push/events',
  topics: [`reviews.${caseId}.*`]
});
```

Components using `PushController` accept this as a property. Components using
`EventStreamController` create it internally from a configured push URL.

### 4.8 Workbench Layout Composition

No layout migration (D4). The existing site structure stays:

**Review Workbench tab** (existing `pr-cases-workbench`):
- Left: `review-spine.ts` — case list + timeline navigation (unchanged)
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

### Batch 1: Push Protocol Infrastructure (M)

1. Add Maven dependencies (push-runtime, push-store-jdbc)
2. Configure WebSocket endpoint path
3. Create PushBroadcastObserver (map CDI events → push topics)
4. Verify JDBC EventStore tables auto-create on startup
5. Add integration test: broadcast event → subscribe → receive

### Batch 2: Dataset Migration (S)

1. Migrate queue-status dataset to push protocol
2. Migrate plan-items dataset
3. Migrate goal-status dataset
4. Migrate case-context dataset
5. Delete GovernanceEventBridge

### Batch 3: Core Intelligence Panels (M)

1. Reshape routing explanation endpoint to match routing-rationale contract
2. Add approval gate endpoint
3. Refactor intelligence-pane.ts to host mosaic components per nodeType
4. Wire approval-gate, routing-rationale, trust-score-panel with endpoints + push topics
5. Integration test: select case → mosaic components render with live data

### Batch 4: Supporting Panels (S)

1. Add audit trail endpoint (ledger entries with Merkle verification)
2. Wire audit-trail-viewer in lifecycle nodeType
3. Wire kpi-metric-row and sla-indicator in Operations tab
4. Wire trust-workbench in Trust tab
5. Wire similarity-panel in case-header nodeType

### Batch 5: Code Diff (S)

1. Add diff endpoint (GitHub API passthrough with caching)
2. Add file list panel or diff nodeType to spine-node-strategy
3. Wire pages-document-diff component
4. Integration test: view PR diff with word-level highlighting

---

## 6. Testing Strategy

**Unit tests:**
- PushBroadcastObserver: verify CDI event → correct topic + payload shape
- Endpoint DTOs: verify JSON serialization matches mosaic component contracts
- Diff endpoint: mock GitHub API, verify before/after parsing and caching

**Integration tests:**
- Push protocol round-trip: broadcast → JDBC persist → subscribe → replay → receive
- Each mosaic component: endpoint returns data → component renders (Quinoa dev mode)
- Dataset migration: verify each migrated dataset receives push updates
- GovernanceEventBridge removal: verify no WebSocket references remain

**E2E verification:**
- Review Workbench: select case → intelligence panels show routing rationale, trust scores,
  approval gate status with live updates
- Diff viewer: select file → word-level diff with minimap renders
- Operations tab: KPI metrics and SLA indicators update in real time

---

## 7. What This Epic Does NOT Do

- Migrate site definition from TypeScript DSL to YAML (D4 — explicitly rejected)
- Replace review-spine or spine-node-strategy (D9 — augment, not replace)
- Retire PrReviewCaseTracker's TrackedEvent buffer (future cleanup)
- Add mosaic components to Merge Queue, Reviewers, Contributors, or System tabs
  (future epics #301, #302)
- Implement JDBC/Redis EventStore — JDBC is adopted, not implemented (it already exists)
- Build coordinate-based grid layout — the existing split-workbench composition is
  sufficient; full grid composition is deferred unless the workbench outgrows it

---

## References

- `review-spine.ts`, `intelligence-pane.ts`, `spine-node-strategy.ts` — issue-216
  workbench implementation
- `datasets.ts` — existing data source definitions with WebSocket triggers
- `GovernanceEventBridge.java` — existing CDI observer for WebSocket events
- `DevtownReviewApi.java`, `DevtownTrustApi.java`, `DevtownGovernanceApi.java`,
  `DevtownComplianceApi.java`, `RoutingExplanationResource.java` — existing REST endpoints
- `JudgmentProjection` (#299) — approval gate quorum data
- `DecisionSignalStore`, `DecisionNarrativePipeline` (#299) — routing explanation data
- `MergeDecisionLedgerEntry`, `ContributorOutcomeLedgerEntry` — devtown ledger entries
- `LedgerEntryRepository` — platform ledger SPI
- `casehub-pages-push-runtime` — push protocol CDI producers
- `casehub-pages-push-store-jdbc` — JDBC EventStore implementation
- `casehub-mosaic` consumer guide — component data contracts, DataSourceMixin,
  EventStreamController, PushController
- `casehub-pages` consumer guide — grid layout, push protocol, document-diff
- `docs/plans/2026-12-25-platform-adoption-roadmap.md` — Epic 3 scope
- `parent/docs/audit/2026-12-25-devtown-audit.md` §3.4 — mosaic/pages capability mapping
