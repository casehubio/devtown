---
layout: post
title: "The Wrapper Is the Anti-Pattern"
date: 2026-12-28
entry_type: note
subtype: diary
projects: [casehubio/devtown]
tags: [mosaic, web-components, architecture, slots, lit]
series: issue-302-contributor-visibility
---

# The Wrapper Is the Anti-Pattern

We were halfway through wiring five mosaic components to devtown's backend when the contributor-workbench stopped me. It was already "wired" — from Epic 3. A custom `devtown-contributor-workbench` element that rebuilt the mosaic component's fleet table, data fetching, and detail layout from scratch, then embedded a `devtown-contributor-detail` component with GitHub intelligence data the mosaic version didn't have.

The mosaic component was installed in the dependency tree but unused. Devtown had wrapped around it.

This is the wrapper pattern, and it's wrong. Not in the sense of "slightly suboptimal" — wrong in the way that makes component libraries worthless. The moment a consumer rebuilds the layout, it owns the layout. The upstream component evolves; the wrapper doesn't track. The consumer team maintains two implementations instead of zero.

![Wrapper vs slot pattern](images/wrapper-vs-slot-pattern.svg)

The fix is the slot + event contract. Mosaic components define named `<slot>` elements where downstream apps inject domain-specific content, plus well-typed `CustomEvent` contracts for data flow. Standard Lit, zero coupling. When a contributor gets selected in the mosaic fleet list, it fires `contributor-selected`; devtown's `devtown-github-intel-panel` listens and populates its GitHub intelligence metrics. The mosaic component owns the layout, the data fetching, the state management. Devtown injects exactly what the mosaic component doesn't know about.

We filed a mosaic issue for the extension points across all five components — `contributor-workbench`, `notification-inbox`, `channel-activity`, `narrative-timeline`, `similarity-panel`. Each gets named slots and typed events. The pattern is the same everywhere: mosaic owns the base experience, devtown enriches it through slots.

## The Adaptation Layer

Two of the five components needed backend adapters before they could render.

The similarity-panel expected `{ caseId: string, similarity: number, outcome: string, resolutionTime: number }`. Devtown's `Precedent` record stores similarity as a `SimilarityScore` (a record with `double score` and `Map<String, Double> breakdown`) and completion time as `java.time.Duration`. Neither serialises to a flat number. `PrecedentDto.from()` flattens both — `similarity.score()` and `completionTime.toSeconds()`. Seven tests verify the Jackson output matches the mosaic contract field-for-field.

The narrative-timeline had a bigger gap. Devtown's `RoutingExplanationService` returns a list of `DecisionSignal` instances — a sealed hierarchy with six subtypes: `RoutingDecision`, `CbrRetrieval`, `TrustAssessment`, `DeliberationOutcome`, `StepOutcome`, `ModelSelection`. The mosaic component expects `NarrativeState` with `StepDecisionSummary` entries grouped by step name, each containing `SignalDigest` records with type, summary, key facts, and confidence.

`NarrativeAdapterService` does the transform. A pattern match on the sealed type extracts type-specific fields:

```java
case TrustAssessment t -> new SignalDigest(
        "TRUST",
        "%s trust: %.2f (threshold %.2f, %s)".formatted(
                t.agentId(), t.trustScore(), t.threshold(),
                t.passed() ? "passed" : "failed"),
        List.of("Agent: " + t.agentId(),
                "Score: " + String.format("%.2f", t.trustScore()),
                // ...
        ),
        t.trustScore()
);
```

The code review caught a real bug here. The first version hardcoded `"review"` as the step name for all signals, collapsing what should be separate timeline steps into one. Signals carry their own `stepName()` — a `RoutingDecision` on the `"assign-reviewer"` step and a `StepOutcome` on `"deliberation"` should produce two distinct steps in the timeline, not one merged step. Grouping by `DecisionSignal::stepName` with a `LinkedHashMap` preserves both the step boundaries and the signal ordering within each step.

## What's Left

The notification-inbox wired cleanly to the platform's existing `NotificationApi` — the query surface we thought we'd need to build already existed. The contributor-workbench wrapper is deleted, replaced by direct mosaic registration with a slotted GitHub intelligence panel.

The channel-activity component remains — the qhorus integration with 11 REST endpoints, PR-to-channel lifecycle management, and presence tracking. That's the next session's work, and it's the most interesting piece: auto-creating a channel per PR review case, adding reviewers as members when they're assigned, and archiving the channel when the PR merges. Qhorus has everything we need — `ChannelManager`, `MessageStore`, `MembershipManager`, `PresenceTracker`, `ReactionManager`. The gap is devtown's REST layer and the lifecycle wiring, not the backend infrastructure.
