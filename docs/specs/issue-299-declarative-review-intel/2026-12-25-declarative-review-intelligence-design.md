# Declarative Review Intelligence — Design Spec

> **Issue:** casehubio/devtown#299
> **Branch:** issue-299-declarative-review-intel
> **Epic:** Epic 2 in the platform adoption roadmap
> **Depends on:** #298 (Foundation Repair) — complete

## Overview

Replace LLM-dependent command interpretation, hand-rolled approval coordination,
and flat CBR matching with platform capabilities that are declarative, explainable,
and cheaper to run.

**Strategic principle (D2):** Each sub-item is a standalone utility with a
one-sentence value proposition, not just a cog in the case orchestration engine.
Users adopt the utility first; the orchestration layer becomes visible when they
need it.

---

## 1. Reflex → Playbook Dispatch

**Value proposition:** Recognised review commands run instantly with zero LLM cost.

**Decisions:** D1 (dual deployment), D2 (utility packaging)

### How It Works

1. PR comment/review arrives via GitHub webhook (or chat, CLI, any text input)
2. `IntentNormaliser.resolve(text, "devtown-review")` pattern-matches against
   registered intent templates
3. If resolved: `ReflexEvaluator.evaluate()` checks confidence bands and produces
   a `ReflexDecision`
   - `Execute` — high confidence, dispatch the playbook step immediately
   - `Confirm` — medium confidence, ask for confirmation before dispatch
   - `Fallthrough` — not recognised, fall through to LLM processing
4. Playbook step writes to case context (e.g., `{humanApproval: {outcome: APPROVED}}`)
5. Engine evaluates goals normally — the case definition remains the single source
   of truth for PR state

### Deployment Model

| Mode | Runtime | Full CDI | Learning | Multi-clause |
|------|---------|----------|----------|-------------|
| Server | Quarkus app (devtown) | yes | yes | yes |
| GitHub Action | Quarkus CLI native image | yes | yes | yes |

Both modes share the same codebase. The GitHub Action is a Quarkus picocli command
compiled to a GraalVM native image running as a Docker container action.

The Action has two tiers of capability:
- **Self-contained:** GitHub-native actions (approve via GitHub API, add label,
  post comment) execute without a devtown server
- **Case-aware:** Actions that write to case context (escalate, hold, queue control)
  call the devtown API and require a running server

### Intent Templates

Defined in YAML, registered per namespace:

```yaml
namespace: devtown-review
intents:
  - name: approve-pr
    patterns: ["approve", "LGTM", "looks good", "ship it", "approved"]
    action: write-case-context
    context-write:
      humanApproval: { outcome: APPROVED }

  - name: request-changes
    patterns: ["request changes", "needs work", "please fix", "not ready"]
    action: write-case-context
    context-write:
      humanApproval: { outcome: REJECTED }

  - name: escalate-security
    patterns: ["needs security review", "flag for security", "security concern"]
    action: write-case-context
    context-write:
      securityReview: { activationSource: manual-escalation }

  - name: escalate-architecture
    patterns: ["needs architecture review", "flag for arch review"]
    action: write-case-context
    context-write:
      architectureReview: { activationSource: manual-escalation }

  - name: add-to-merge-queue
    patterns: ["add to merge queue", "queue for merge", "merge when ready"]
    action: write-case-context
    context-write:
      policy: { mergeQueueEnabled: true }

  - name: hold-pr
    patterns: ["hold", "wait", "don't merge", "pause"]
    action: write-case-context
    context-write:
      hold: { active: true, reason: "manual hold" }
```

Multi-clause commands ("approve and add to merge queue") are handled by
`DecomposingIntentNormaliser`, which splits clauses and resolves each independently.

### Dependencies to Add

- `casehub-platform-intent-normaliser` (new dependency for devtown)
- `casehub-platform-playbook-runner` (optional — if playbooks go beyond context writes)

### Where It Wires In

The reflex pre-filter intercepts in `PrReviewApplicationService.signalReviewSubmitted()`.
Before dispatching to LLM-based interpretation, check the reflex path:

```
signalReviewSubmitted(review)
  → reflexEvaluator.evaluate(review.body(), namespaces, context, review.author())
  → if Execute: apply playbook step, skip LLM
  → if Fallthrough: proceed to LLM interpretation as today
```

### Testing Strategy

- Unit: IntentNormaliser resolves known patterns → correct IntentResolution
- Unit: ReflexEvaluator produces Execute/Confirm/Fallthrough for each confidence band
- Integration: Full path from PR comment text → case context update
- E2E: GitHub Action receives webhook event → processes command → verifies outcome

---

## 2. Declarative Approval Gates

**Value proposition:** M-of-N quorum-based PR approval with one configurable policy.

**Decision:** D3 (replace, not layer)

### How It Works

Replace the existing `human-approval` binding with a unified `JudgmentProjection`-
backed approval mechanism. The existing single-reviewer gate is `Threshold(minApprovals=1)`.

`JudgmentProjection` operates on a channel — it folds reviewer messages into judgment
state: DONE → APPROVE, DECLINE → REJECT. `JudgmentAgreementPolicy` evaluates whether
the quorum is reached.

### Integration with Case Definition

The existing `human-approval` binding uses `JudgmentTarget` (a single task). To use
`JudgmentProjection` (channel-based), we need to bridge the two:

**Approach:** Create a `JudgmentProjectionBinding` that:
1. Opens a qhorus channel for the PR approval scope
2. Assigns N reviewers (from routing/CBR) as channel participants
3. Wraps `JudgmentProjection` to fold incoming review submissions into judgment state
4. When agreement is reached, writes `{humanApproval: {outcome: APPROVED/REJECTED}}`
   to case context
5. The case definition's goals evaluate normally

The binding replaces the `human-approval` entry in `PrReviewCaseDefinition.build()`.

### Policy Configuration

Configurable per risk level via preferences:

| Risk Level | Default Policy | Reviewers |
|------------|---------------|-----------|
| Low | Threshold(1) | 1 reviewer |
| Medium | Threshold(1) | 2 reviewers (1 required) |
| High | Majority | 3 reviewers (2 required) |
| Critical | Unanimous | All assigned reviewers |

Risk level is derived from the existing code analysis (security-sensitive,
architecture-crossing, lines-changed).

### Available Policies

- `UnanimousJudgmentAgreement` — all reviewers must approve
- `MajorityJudgmentAgreement` — approvals exceed half the reviewer count
- `ThresholdJudgmentAgreement(minApprovals)` — N or more approvals

ESCALATED outcome (from JudgmentProjection) maps to the existing human escalation
tier (Tier 4 of the failure cascade).

### Testing Strategy

- Unit: JudgmentProjection folds messages correctly for each policy
- Unit: Risk level → policy mapping
- Integration: Multiple review submissions → quorum reached → case context updated
- HITL: Pre-seed context per PP-20260521-134c38

---

## 3. Routing Explanations

**Value proposition:** See why each reviewer was selected — audit trail with zero LLM cost.

**Decision:** D4 (case context + API)

### How It Works

Instrument existing reviewer selection code to emit `DecisionSignal` events.
`DecisionNarrativePipeline` L1 (heuristic) accumulates signals per step and
generates human-readable summaries without LLM calls.

### Signal Emission Points

| Code Path | Signal Type | Key Fields |
|-----------|------------|------------|
| Reviewer agent selection | `RoutingDecision` | selectedAgentId, score, candidates, reason |
| CBR retrieval | `CbrRetrieval` | retrievedCount, topSimilarity, topCaseOutcome |
| Trust evaluation | `TrustAssessment` | agentId, trustScore, threshold, passed |
| Capability dispatch | `StepOutcome` | status, workerId, elapsed |

### Surfacing

1. **Case context:** L1 step summaries written to `routingExplanation` key.
   Available to goals, bindings, and the UI via the standard case context path.
2. **API:** Queryable via REST/GraphQL endpoint. Returns the accumulated
   `DecisionSignal` records and L1 summary for a given case/PR.

### L2 (LLM synthesis) — Parked

L2 uses a `ChatModel` to synthesise a narrative from L1 step summaries. Parked
per the roadmap — graduates when users report L1 output is insufficient.

### Dependencies

`DecisionNarrativePipeline`, `DecisionSignal`, and all 6 signal subtypes are in
`casehub-agency-core`, already a devtown dependency.

### Testing Strategy

- Unit: Each code path emits the correct signal type with expected fields
- Unit: L1 summariser produces readable output from test signals
- Integration: Full reviewer selection → signals emitted → summary in case context

---

## 4. Richer Reviewer Matching (CBR Upgrade)

**Value proposition:** Reviewer matching uses temporal patterns and structured
profiles, not just file-path overlap.

**Decision:** D5 (migrate + two new dimensions)

### Migration: PrFeatureVector → FeatureValue

| Current (PrFeatureVector) | New (FeatureValue) | Similarity |
|---------------------------|-------------------|------------|
| `changedPaths: Set<String>` | `StringListVal` | Jaccard (same as today) |
| `modules: Set<String>` | `StringListVal` | Jaccard (same as today) |
| `languages: Set<String>` | `StringListVal` | Jaccard (same as today) |
| `linesChanged: int` | `NumberVal` | Linear decay (same as today) |
| `contributor: String` | `StringVal` | Exact match (same as today) |

The first five dimensions produce identical results — this is a type system migration,
not a behavioral change. `WeightedJaccardSimilarity` is replaced by `CbrSimilarityScorer`
with equivalent weights.

### New Dimensions

**Reviewer history (TimeSeries):**
- Review frequency and recency for similar code paths over time
- Data source: case completion events (internal tracking) + GitHub API (review history)
- `FeatureField.TimeSeries` with inner fields: review count (Numeric),
  days-since-last-review (Numeric)
- Similarity: DTW distance — penalises reviewers who haven't reviewed similar code recently

**Reviewer profile (StructVal):**
- Expertise areas, review quality score, average response time
- Data source: accumulated from CBR feedback loop (D6) and case outcomes
- `FeatureValue.StructVal` with nested `StringListVal` (expertise),
  `NumberVal` (quality score), `NumberVal` (avg response hours)
- Similarity: recursive CbrSimilarityScorer — matches profiles structurally

### Schema Definition

```java
List<FeatureField> schema = List.of(
    FeatureField.categoricalList("changedPaths"),
    FeatureField.categoricalList("modules"),
    FeatureField.categoricalList("languages"),
    FeatureField.numeric("linesChanged"),
    FeatureField.categorical("contributor"),
    FeatureField.timeSeries("reviewerHistory")
        .timestampField("reviewDate")
        .innerFields(
            FeatureField.numeric("reviewCount"),
            FeatureField.numeric("daysSinceLastReview"))
        .build(),
    FeatureField.nestedObject("reviewerProfile")
        .innerFields(
            FeatureField.categoricalList("expertise"),
            FeatureField.numeric("qualityScore"),
            FeatureField.numeric("avgResponseHours"))
        .build()
);
```

### Impact on Existing Code

- `PrFeatureVector` retained as the domain record — a new adapter converts it
  to `Map<String, FeatureValue>` for scoring
- `WeightedJaccardSimilarity` deleted — replaced by `CbrSimilarityScorer.score()`
- `SimilarityMetric` interface updated to work with `FeatureValue` maps
- `CbrRetrievalService` updated to use `CbrSimilarityScorer`
- `Precedent` record updated to carry `FeatureValue`-based vectors

### Testing Strategy

- Unit: Adapter correctly converts PrFeatureVector → FeatureValue map
- Unit: CbrSimilarityScorer with the new schema produces equivalent results
  to WeightedJaccardSimilarity for the original 5 dimensions
- Unit: TimeSeries similarity penalises stale reviewers
- Unit: StructVal similarity matches reviewer profiles
- Integration: End-to-end retrieval with new dimensions

---

## 5. CBR Feedback Loop

**Value proposition:** Review outcomes improve future reviewer matching automatically.

**Decision:** D6 (per-capability + case-level)

### How It Works

After reviews complete, call `CbrRecordLifecycle.recordOutcome()` to update case
confidence via EMA (exponential moving average, default learning rate 0.2).

### Two Levels of Feedback

**Per-capability (after each capability completes):**
- Observe capability completion events (security review approved, style check rejected, etc.)
- Compute success rate for the specific reviewer + capability combination
- Call `recordOutcome(caseId, CbrOutcome.of(successRate, detail, now), tenantId)`
- Feeds dimension-specific matching: "reviewer X approved 90% of security reviews
  on similar PRs"

**Case-level (after case completes):**
- Observe case completion event
- Compute aggregate success rate across all capabilities
- Call `recordOutcome(caseId, CbrOutcome.of(aggregateRate, summary, now), tenantId)`
- Feeds overall confidence for case-level retrieval

### Wiring

The feedback observer is a CDI event listener on case/capability completion events.
No changes to the case definition — this is pure observation.

```java
@ApplicationScoped
public class CbrFeedbackObserver {

    @Inject CbrRecordLifecycle cbrLifecycle;

    void onCapabilityCompleted(@Observes CapabilityCompletedEvent event) {
        double rate = event.outcome().equals("APPROVED") ? 1.0 : 0.0;
        cbrLifecycle.recordOutcome(
            event.caseId(),
            CbrOutcome.of(rate, event.capabilityName() + ":" + event.outcome(), Instant.now()),
            event.tenantId());
    }

    void onCaseCompleted(@Observes CaseCompletedEvent event) {
        cbrLifecycle.recordOutcome(
            event.caseId(),
            CbrOutcome.of(event.aggregateSuccessRate(), "case-complete", Instant.now()),
            event.tenantId());
    }
}
```

### Dependencies

`CbrRecordLifecycle` and `CbrOutcome` are in `casehub-neocortex-memory-api`.
The `recordOutcome` default learning rate (0.2) can be overridden per call if needed.

### Testing Strategy

- Unit: CbrOutcome.of() correctly classifies SUCCESS/PARTIAL/FAILURE from rate
- Unit: Observer emits correct outcomes for each capability result
- Integration: Case completes → outcomes recorded → next retrieval reflects updated confidence

---

## Implementation Order

1. **Reflex → playbook dispatch** — highest demo value, most independent, validates
   the utility packaging model
2. **Declarative approval gates** — builds on reflex (approval commands dispatch
   through the same path)
3. **Routing explanations** — instrumentation of existing code, independent of 1-2
4. **CBR upgrade** — foundational for feedback loop, internal improvement
5. **CBR feedback loop** — depends on CBR upgrade, completes the learning cycle

Items 1-3 are user-facing utilities with standalone value. Items 4-5 are internal
quality improvements that make the system learn.

---

## Cross-Cutting Concerns

### Protocol Compliance

- **HITL test pre-seeding (PP-20260521-134c38):** Any new capability bindings
  (reflex dispatch, approval gates) need HITL tests with pre-seeded context keys
- **Failure cascade (PP-20260618-fc6a53):** Approval gates using JudgmentProjection
  should follow the 4-tier failure cascade for DECLINED/FAILED/EXPIRED outcomes

### Platform Dependencies to Add

| Module | For |
|--------|-----|
| `casehub-platform-intent-normaliser` | Reflex dispatch (item 1) |
| `casehub-platform-playbook-runner` | Playbook execution (item 1, if needed) |
| `casehub-neocortex-cbr-algorithms` | CbrSimilarityScorer (item 4) |

`casehub-agency-core` (JudgmentProjection, DecisionNarrativePipeline) is already
a dependency.

### Application Layer Rule

All five items belong in devtown (application tier), not the foundation:
- Reflex templates and playbooks are domain-specific to PR review
- Approval gate policies are review-domain configuration
- Routing explanations instrument devtown's reviewer selection
- CBR features model PR review attributes
- Feedback loops observe review outcomes

The platform provides the engines; devtown provides the domain wiring.

---

## References

- Platform audit: `parent/docs/audit/2026-12-25-devtown-audit.md` §3.1
- Platform adoption roadmap: `docs/plans/2026-12-25-platform-adoption-roadmap.md` Epic 2
- IntentNormaliser: `platform/platform-api/.../nlp/IntentNormaliser.java`
- ReflexEvaluator: `platform/intent-normaliser/.../intent/ReflexEvaluator.java`
- JudgmentProjection: `agency/agency-core/.../judgment/protocol/JudgmentProjection.java`
- DecisionNarrativePipeline: `agency/agency-core/.../narrative/DecisionNarrativePipeline.java`
- FeatureValue: `neocortex/memory-api/.../cbr/FeatureValue.java`
- CbrSimilarityScorer: `neocortex/cbr-algorithms/.../CbrSimilarityScorer.java`
- CbrOutcome: `neocortex/memory-api/.../cbr/CbrOutcome.java`
- Existing case definition: `review/.../PrReviewCaseDefinition.java`
- Existing CBR: `domain/.../cbr/PrFeatureVector.java`, `WeightedJaccardSimilarity.java`
- Protocol PP-20260521-134c38: HITL test pre-seeding
- Protocol PP-20260618-fc6a53: Failure cascade pattern
- Platform issue: casehubio/platform#1214 (intent-normaliser-core extraction)
- 2026 AI PR review landscape: PR-Agent, Copilot code review, LinearB research
