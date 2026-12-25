# DevTown Platform Adoption Roadmap

> **Source:** Platform audit Dec 2026 — `parent/docs/audit/2026-12-25-platform-audit.md`
> and `parent/docs/audit/2026-12-25-devtown-audit.md`
>
> **Scope:** Practical adoption items only. Research/speculative items listed separately
> at the end — they graduate to epics only when a concrete need surfaces.

---

## Epic 1: Foundation Repair (#298)

Fix broken code and align with current platform conventions before any new features.

| Item | What | Effort |
|------|------|--------|
| Complete ChatModel migration | Fix `DescriptorDrivenCodeAnalysisAgent` + `DescriptorDrivenReviewerAgentProducer` — still reference `AgentProvider` with old constructor. `LlmReviewerAgentTest` still creates `AgentProvider` instances. | S |
| `@ChatTimeout` on LLM calls | Add `@ChatTimeout` annotation, configure `casehub.platform.agent.chat-timeout` default | XS |
| ARC42STORIES.MD | Update Quarkus 3.32.2→3.39.3, `0.2-SNAPSHOT`→`0.4-SNAPSHOT`, `casehub-work-engine-adapter`→`casehub-engine-work-adapter` | XS |
| Verify `@RolesAllowed` | Confirm OIDC module is active, annotations not inert (devtown#71) | XS |
| Evaluate `coordination-api` | Check if devtown can depend on lighter `casehub-coordination-api` instead of full `engine-api` for coordination types | S |

**Gate:** Clean build, all tests pass, RBAC confirmed enforced.

---

## Epic 2: Declarative Review Intelligence (#299)

The highest-value backend capabilities — make reviewer selection explainable, approval
gates declarative, and review commands parseable.

| Item | Platform capability | What it replaces | Effort |
|------|---------------------|-----------------|--------|
| **Reflex → playbook dispatch** | Platform `IntentNormaliser` → `ReflexEvaluator` → playbook runtime. Recognized commands bypass LLM entirely — pattern matching dispatches to YAML playbook steps. No LLM call on the happy path. | LLM-routed command handling | M |
| Declarative approval gates | Agency `JudgmentProjection` — quorum-based, configurable M-of-N policy, ESCALATED outcome | Hand-rolled approval coordination | M |
| Routing explanations | Agency `DecisionNarrativePipeline` L1 (heuristic, no LLM) — accumulate `DecisionSignal` records, format as text | No explanations today | M |
| Richer reviewer matching | Neocortex CBR typed features — `FeatureValue` sealed hierarchy, `TimeSeries` for commit frequency, `StructVal` for reviewer profiles, `CbrSimilarityScorer` weighted scoring | Basic `Map<String,Object>` CBR | M |
| CBR feedback loop | Neocortex `recordOutcome(CbrOutcome)` — record whether CBR-suggested reviewers produced good review outcomes, EMA confidence adjustment | No feedback loop | S |

**Gate:** Reviewer selection has an audit trail. Approval gates are quorum-based.
Review commands parse from natural language.

---

## Epic 3: Review Intelligence UI (#300)

Wire backend intelligence to mosaic components. The Review Intelligence Workbench
becomes a real product surface.

| Item | Component | What it shows | Effort |
|------|-----------|--------------|--------|
| Approval gate UI | mosaic `approval-gate` | Structured quorum decision point | S |
| Routing rationale | mosaic `routing-rationale` | "Why this reviewer?" with trust signals | S |
| Trust visibility | mosaic `trust-score-panel` + `trust-workbench` + `trust-feedback-display` | Reviewer trust before/during/after review | S |
| Review metrics | mosaic `kpi-metric-row` + `sla-indicator` | SLA countdown, breach status, review KPIs | S |
| Audit trail | mosaic `audit-trail-viewer` | Ledger entry viewer for review audit | S |
| Code diff | pages `pages-document-diff` | Word-level diff with minimap, heading nav | S |
| Real-time updates | pages push protocol (JDBC `EventStore`) | Live review status without polling | M |
| Workbench layout | pages grid layout system | Coordinate-based dashboard composition for the Review Intelligence Workbench | M |

**Gate:** Reviewers and PR authors can see why decisions were made. Trust is visible.
SLAs are tracked visually.

---

## Epic 4: Operations & Integration (#301)

Make merge operations safer and integrate properly with platform infrastructure.

| Item | Platform capability | What it does | Effort |
|------|---------------------|-------------|--------|
| Merge safety gates | Platform `@RequiresConfirmation` | Human-in-the-loop for merge, force-push, branch delete | S |
| Status notifications | Platform notification pipeline — subscription engine, delivery tracking, digest batching | SLA breach alerts, queue status, review outcome notifications | M |
| GitHub API modernisation | Platform `ServiceConnectionProvider` | OAuth token reuse, transparent refresh, incremental consent — replaces custom token management | M |
| GitHub auth UI | pages `pages-auth` | OAuth credential management UI for GitHub tokens | M |

**Gate:** Destructive operations require confirmation. Notifications go through
platform pipeline. GitHub API calls use platform OAuth.

---

## Epic 5: Contributor Visibility (#302)

Complete the UI surface with contributor-facing components.

| Item | Component | What it shows | Effort |
|------|-----------|--------------|--------|
| Contributor dashboard | mosaic `contributor-workbench` | Contributor intake and outcome summary | S |
| Notification inbox | mosaic `notification-inbox` | PR review notifications with subscription CRUD | S |
| Channel feed | mosaic `channel-activity` | Review discussion channel activity | S |
| Decision timeline | mosaic `narrative-timeline` | Decision narrative visualization | S |
| Similar PRs | mosaic `similarity-panel` | Past similar PRs with outcomes | S |

**Gate:** Contributors can see their review history, notifications, and similar past PRs.

---

## Parked — Not Practical Without a Concrete Need

These are real platform capabilities but lack a clear, proven use case in devtown's
PR review domain. They graduate to epics only when a specific problem surfaces that
they solve.

| Item | Why it's parked | What would unpark it |
|------|----------------|---------------------|
| Decision Narrative L2 (LLM synthesis) | Unknown cost/benefit for review explanations | Users complain L1 heuristic output is unreadable |
| ConversationProjection (convergence detection) | Reviewers approve or request changes — they don't negotiate. Convergence detection needs an LLM and a definition of "convergence" for PR review. | Complex PRs with 3+ reviewers actively debating become common |
| CbrPlanAdapter for merge batching | Merge batching is already deterministic (dependency ordering, CI constraints). What would CBR add? | Demonstrate a case where historical patterns outperform the current algorithm |
| Normative conflict resolution | Do devtown's real users have competing multi-level policies? | Multi-level policy hierarchies actually exist in deployment |
| BehavioralSignalStore | Do reviewer agents DECLINE often enough for adaptive routing? | Instrument decline rates — if >5%, it's worth it |
| CapabilitySpecializationStore | Needs a cross-vocabulary ontology maintained by someone | Multiple language-specific reviewer vocabularies in active use |
| MindMap / Knowledge Graph | What does it tell you that CBR with TimeSeries doesn't? | A concrete query the graph answers and CBR can't |
| Governance act detection | Detecting governance in PR comments is NLP research | Regulated deployment where governance utterances have legal weight |
| Simulation framework | Is Mockito actively causing false passes/fails? | Mock fidelity problems surface in real test failures |
| PatternModel for workflow | Is review orchestration complex enough for a formal model? | Multi-stage review workflows (security → architecture → code → approval) |
| ACL | Is the permission model more complex than role-based? | Per-repository or per-team grants that differ from role |
| Entity tokenisation | GDPR erasure of developer names in memory text | GDPR compliance becomes a deployment requirement |
