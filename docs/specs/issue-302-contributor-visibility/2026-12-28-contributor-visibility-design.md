# Contributor Visibility — Design Spec

> **Issue:** devtown#302
> **Scale:** M | **Complexity:** Med
> **Dependencies:** mosaic#363 (extension points), platform#1221 (SubscriptionApi)

## Overview

Complete the contributor-facing UI surface by wiring 5 mosaic components
to devtown's backend: contributor-workbench, notification-inbox,
channel-activity, narrative-timeline, similarity-panel. Each component
uses mosaic's slot + event extension mechanism (D4) — no wrapper components.

## Architecture

Three dependency-ordered layers (D7):

1. **Mosaic upstream** (mosaic#363) — named slots and event contracts on
   all 5 components. Must land before devtown wiring begins.
2. **Platform upstream** (platform#1221) — `SubscriptionApi` REST surface
   over existing `SubscriptionStore`. XS/Low.
3. **Devtown integration** — this spec covers this layer.

### Extension Pattern

All 5 components follow the same integration pattern (D4):

```
mosaic component (direct, no wrapper)
  ├── endpoint prop → devtown REST API
  ├── slot="..." → devtown custom elements (domain-specific content)
  └── events → devtown event handlers (cross-component communication)
```

Devtown registers mosaic components directly via `registerPanel()` and
injects domain-specific content through named slots. The existing Epic 3
wrapper pattern (`devtown-*` elements that rebuild the mosaic layout) is
not used.

## Component Specifications

### 1. similarity-panel

**Gap:** Data shape verification only.

**Backend:**
- Existing: `GET /api/devtown/reviews/{caseId}/similar-cases` returns
  `List<Precedent>` from `DevtownReviewApi`
- Verify: Java `Precedent` record serializes to match mosaic's expected
  shape: `{ caseId: string, similarity: number, outcome: string,
  resolutionTime: number }`
- If mismatch: add Jackson annotations or a DTO adapter

**Frontend:**
- Register `agency-similarity-panel` via `registerPanel("similarity-panel",
  "agency-similarity-panel")`
- Mount with `hostPanel("similarity-panel", { endpoint:
  "/api/devtown/reviews" })`
- Build `devtown-precedent-detail` element for `slot="detail-panel"` —
  shows review-specific outcome data (reviewer comments summary, approval
  chain, review duration breakdown)
- Listen for `precedent-selected` event to populate detail panel

**Effort:** XS

### 2. narrative-timeline

**Gap:** Response format adapter.

**Backend:**
- Existing: `GET /api/v1/reviews/{caseId}/routing-explanation` returns
  `RoutingExplanationResponse` (selected reviewer, alternatives, signal
  entries, text summary) from `RoutingExplanationResource`
- New: `GET /api/devtown/reviews/{caseId}/narrative` endpoint that
  transforms `RoutingExplanationResponse` → mosaic `NarrativeState`:
  - Map `DecisionSignal` entries → `StepDecisionSummary[]`
  - Map signal types (ROUTING, CBR, TRUST, DELIBERATION, STEP_OUTCOME)
    → `SignalDigest[]` (summary, keyFacts, confidence)
  - Map text summary → `DecisionNarrative` (explanation, evidenceSources,
    confidence)
- Service: `NarrativeAdapterService` performs the transformation

**Frontend:**
- Register `agency-narrative-timeline` directly
- Mount with endpoint pointing at the new `/narrative` path
- Build `devtown-signal-renderer` element for `slot="signal-renderer"` —
  renders devtown-specific signal visualizations (routing decision tree,
  CBR match strength bars, trust dimension radar)
- Listen for `step-selected` event for cross-component navigation

**Effort:** S

### 3. contributor-workbench

**Gap:** Refactor from wrapper to direct mosaic usage with slots.

**Backend:**
- Existing: `GET /api/devtown/reviews/contributors` and
  `GET /api/devtown/reviews/contributors/{actorId}` from `DevtownReviewApi`
- No backend changes needed

**Frontend:**
- Delete `devtown-contributor-workbench` wrapper component
  (`app/src/main/webui/src/components/contributor-workbench.ts`)
- Delete `devtown-contributor-detail` if it only existed to serve the
  wrapper (verify no other consumers)
- Register `agency-contributor-workbench` directly via `registerPanel()`
- Mount with `hostPanel("contributor-workbench",
  { endpoint: "/api/devtown/reviews" })`
- Build `devtown-github-intel-panel` element for `slot="detail-extra"` —
  shows GitHub-specific data (PR velocity, review turnaround, language
  breakdown, contribution heatmap)
- Listen for `contributor-selected` event to populate the slot content

**Effort:** S

### 4. notification-inbox

**Gap:** Wire platform notification APIs; build review-specific renderer.

**Backend:**
- Add Maven dependencies on platform notification modules:
  `casehub-platform-notifications-api`, `casehub-platform-notifications-jpa`
- Platform provides: `NotificationApi` (list, mark-read, dismiss),
  `NotificationSuppressionApi` (mute, snooze),
  `NotificationPreferenceApi` (preferences),
  `SubscriptionApi` (platform#1221 — CRUD)
- Devtown's existing notification bridges (`PushNotificationDeliverer`,
  `ReviewAssignmentNotificationBridge`, `SlaBreachNotificationBridge`)
  already produce notifications — they write to the platform store

**Frontend:**
- Register `agency-notification-inbox` directly
- Mount with endpoint pointing at platform notification API base path
- Build `devtown-notification-renderer` element for
  `slot="notification-content"` — renders review-specific notification
  types:
  - Review assignment: reviewer name, PR title, priority level
  - SLA breach: breach tier, time overdue, escalation path
  - Merge outcome: merge status, CI result, branch cleanup
  - Approval gate: quorum progress, remaining approvers
- Listen for `notification-action` event for custom actions (jump to PR,
  reassign reviewer)

**Effort:** S

### 5. channel-activity

**Gap:** Qhorus dependency + REST layer + PR-channel lifecycle.

**Backend:**
- Add Maven dependency: `casehub-qhorus-api`, `casehub-qhorus-runtime`
  (or whichever modules expose the SPIs and JPA implementations)
- New `DevtownChannelApi` REST resource (`@McpDomain("devtown/channels")`,
  `basePath="/api/devtown/channels"`):
  - `GET /channels` — list channels (wraps `ChannelReader.scan()`)
  - `GET /channels/{id}` — channel detail (wraps `ChannelReader.findById()`)
  - `GET /channels/{id}/messages` — message history (wraps
    `MessageReader.scan()` with `MessageQuery`)
  - `POST /channels/{id}/messages` — send message (wraps
    `MessageStore.put()`)
  - `GET /channels/{id}/members` — member list (wraps
    `MembershipManager.listMembers()`)
  - `POST /channels/{id}/members` — join channel
  - `DELETE /channels/{id}/members/{memberId}` — leave channel
  - `GET /channels/{id}/presence` — presence state (wraps
    `PresenceTracker.getChannelPresence()`)
  - `POST /messages/{id}/reactions` — add reaction (wraps
    `ReactionManager.react()`)
  - `DELETE /messages/{id}/reactions/{emoji}` — remove reaction
- New `PrChannelLifecycleService`:
  - On PR review case creation → auto-create a qhorus channel
    (name: `pr-{owner}-{repo}-{number}`)
  - On reviewer assignment → auto-add reviewer as channel member
  - On PR close/merge → archive the channel (don't delete — history
    matters for similarity queries)
  - CDI observer on existing review lifecycle events to trigger
    channel operations

**Frontend:**
- Register `agency-channel-activity` directly
- Mount with endpoint pointing at `/api/devtown/channels`
- Build `devtown-pr-context-sidebar` element for `slot="sidebar-extra"` —
  shows PR context (diff stats, review status, CI status, related cases)
- Build `devtown-pr-message-badge` element for `slot="message-context"` —
  shows PR event type badges alongside messages (comment, approval,
  request-changes, merge)
- Listen for `channel-selected` and `message-action` events for
  cross-component navigation

**Effort:** M

## Data Flow

```
GitHub webhook → devtown review lifecycle
  ├── PR created → channel created (PrChannelLifecycleService)
  ├── Reviewer assigned → channel member added + notification sent
  ├── Review submitted → channel message + notification
  ├── PR merged → channel archived + notification
  └── SLA breach → notification

Platform notification store ← notification bridges
  └── notification-inbox reads via NotificationApi

Qhorus channel store ← PrChannelLifecycleService
  └── channel-activity reads via DevtownChannelApi

Existing review intelligence ← routing explanation service
  └── narrative-timeline reads via NarrativeAdapterService

Existing CBR ← similarity service
  └── similarity-panel reads via existing endpoint
```

## Migration: Epic 3 Wrappers

The existing Epic 3 components use wrapper elements. This epic does NOT
refactor them — only `contributor-workbench` is replaced because it's
in scope. The pattern established here (direct mosaic + slots) becomes
the template for migrating the remaining wrappers in a future cleanup
issue.

Wrappers to migrate later (not in scope):
- `devtown-approval-gate-panel`
- `devtown-routing-rationale`
- `devtown-trust-panel`
- Other Epic 3 wrapper components

## Batching

Work splits into 3 natural sessions (D7 dependency order):

**Batch 1:** similarity-panel + narrative-timeline (XS + S)
- Smallest gaps, no cross-repo dependencies beyond mosaic#363
- Verifies the slot+event pattern works end-to-end

**Batch 2:** contributor-workbench + notification-inbox (S + S)
- Contributor-workbench refactors from wrapper to slots
- Notification-inbox depends on platform#1221 landing

**Batch 3:** channel-activity (M)
- Largest item — qhorus dependency, REST layer, lifecycle service
- Benefits from pattern confidence built in batches 1-2

## Risks

| Risk | Mitigation |
|------|------------|
| Mosaic slot design doesn't fit devtown's needs | Slot names and events specified in mosaic#363 — iterate before devtown starts |
| Qhorus API surface is larger than needed | DevtownChannelApi wraps only the subset devtown uses — no full exposure |
| Existing notification bridges write to wrong store | Verify bridges write to platform NotificationStore, not a local store |
| Precedent data shape mismatch | Verify before coding — if mismatched, Jackson annotations are cheaper than a DTO layer |

## References

- devtown#302 — Epic: Contributor Visibility
- mosaic#363 — Add named slots and event contracts to 5 components
- platform#1221 — Add SubscriptionApi REST surface
- `docs/plans/2026-12-25-platform-adoption-roadmap.md` Epic 5
- `parent/docs/audit/2026-12-25-devtown-audit.md` §3.4
- Qhorus: `ChannelsApi`, `MessageStore`, `MembershipManager`, `PresenceTracker`, `ReactionManager`
- Platform: `NotificationApi`, `NotificationSuppressionApi`, `NotificationPreferenceApi`, `SubscriptionStore`
- `app/src/main/webui/src/components/contributor-workbench.ts` — existing wrapper (to be replaced)
- `RoutingExplanationResource` — existing endpoint (to be adapted)
- `DevtownReviewApi` — existing endpoints for contributors and similar cases
