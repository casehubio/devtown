# Handoff — issue-298-foundation-repair

## What happened

#298 (Foundation Repair) complete:
- ChatModel migration finished — `DescriptorDrivenCodeAnalysisAgent`, producer, test
- coordination-api package alignment — 10 imports updated for engine extraction
- ARC42STORIES.MD versions updated (Quarkus 3.39.3, 0.4-SNAPSHOT)
- `@RolesAllowed` verified active (OIDC module wired, 4 API classes)
- `@ChatTimeout` already active via platform `RouterBeans` (PT2M default)

Build compiles clean.

## Next action

Land #298 (close ceremony), then start #299 (Declarative Review Intelligence).

## References

| Artifact | Path |
|----------|------|
| Roadmap | `docs/plans/2026-12-25-platform-adoption-roadmap.md` |
| Queue | `.notes/.plan` — #298 done, #299–#302 queued |
