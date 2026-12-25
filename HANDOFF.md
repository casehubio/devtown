# Handoff — issue-298-foundation-repair

## What happened

Full platform audit across all 31 CaseHub repos (Oct–Dec 2026). Produced:
- Platform-wide audit: `parent/docs/audit/2026-12-25-platform-audit.md`
- Devtown-specific audit: `parent/docs/audit/2026-12-25-devtown-audit.md`
- Reusable audit instructions: `parent/docs/audit/app-repo-audit-instructions.md`
- Roadmap: `docs/plans/2026-12-25-platform-adoption-roadmap.md`
- Blog: `docs/blog/2026-12-25-mdp01-the-roadmap-that-earns-its-name.md` (5 SVGs)
- 5 GitHub epics (#298–#302) filed and queued in `.notes/.plan`

## Key finding

ChatModel migration is half-finished — `DescriptorDrivenCodeAnalysisAgent` and
`DescriptorDrivenReviewerAgentProducer` still reference `AgentProvider`. Likely
doesn't compile. This is the first task in #298.

## Next action

Start #298 (Foundation Repair): fix broken ChatModel code, update stale
ARC42STORIES.MD, verify RBAC, add `@ChatTimeout`, evaluate `coordination-api`.

## References

| Artifact | Path |
|----------|------|
| Platform audit | `parent/docs/audit/2026-12-25-platform-audit.md` |
| Devtown audit | `parent/docs/audit/2026-12-25-devtown-audit.md` |
| Roadmap | `docs/plans/2026-12-25-platform-adoption-roadmap.md` |
| Blog | `docs/blog/2026-12-25-mdp01-the-roadmap-that-earns-its-name.md` |
| Queue | `.notes/.plan` — #298 active, #299–#302 queued |
