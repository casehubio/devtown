---
layout: post
title: "Channels All the Way Down"
date: 2026-12-28
entry_type: note
subtype: diary
projects: [casehubio/devtown]
tags: [qhorus, channels, cdi, oauth, architecture]
series: issue-302-contributor-visibility
---

# Channels All the Way Down

Previous in this series: [The Wrapper Is the Anti-Pattern](2026-12-28-mdp01-the-wrapper-is-the-anti-pattern.md)

The channel-activity component was the last piece of the contributor visibility epic, and the most revealing. The previous four components — similarity, narrative, contributor workbench, notification inbox — wired to APIs that already existed. This one needed plumbing that didn't.

Devtown needed a REST layer over qhorus's channel operations, a lifecycle service to create and archive PR review channels automatically, and two slotted web components for the mosaic panel. The API was straightforward: `DevtownChannelApi` wraps `ChannelService`, `MessageService`, `MembershipManager`, and `ReactionManager` behind `@McpDomain("devtown/channels")`, scoped to PR review channels via a name prefix filter. The same pattern as `DevtownReviewApi` — platform query/mutation annotations, paged results, Jackson DTOs.

The interesting part was the lifecycle.

## PR Channels as CDI Side Effects

`QhorusPrReviewService` already creates qhorus channels for structured speech-act messaging — `pr-review-{number}/work`, `/observe`, `/oversight`. Those are typed channels with constrained `allowedTypes` for the COMMAND/DONE/DECLINE protocol. The contributor-facing discussion channel is different: `APPEND` semantic, open to `EVENT` messages, designed for the activity feed, not for the review protocol.

`PrChannelLifecycleService` observes two CDI events. `WorkItemLifecycleEvent` with type `.created` and the `human-decision:pr-approval` tag fires when a reviewer is assigned — the service calls `ChannelService.findOrCreate()` with the discussion channel name and adds the reviewer as a member. `CaseLifecycleEvent` with `COMPLETED` or `CANCELLED` status fires when the PR closes — the service pauses the channel, which archives it without deleting the message history. Similarity queries still work over archived channels.

The channel naming needed sanitisation. `WorkItem.scope()` returns something like `owner/repo#42`, and qhorus validates channel name segments against `[a-z][a-z0-9]*(-[a-z0-9]+)*`. The `#` and mixed case needed stripping. A `sanitize()` method lowercases, replaces `#` with `-`, and collapses consecutive hyphens. The final channel name: `pr-review-owner-repo-42/discussion`.

## The OAuth Dependency That Wasn't

The other issue this session closed — wiring `casehub-platform-authn-social-jpa` to activate the OAuth token provider — looked trivial on paper. Add a dependency, add config properties, done. The `OAuthGitHubTokenProvider` was already written; it just fell through to the NoOp because `ServiceConnectionProviderCore` wasn't on the classpath.

The first attempt pulled in `casehub-platform-authn` — the full CDI wiring module that produces `ServiceConnectionProviderCore`. It also produces an authentication router, a provisioning flow orchestrator, JWT issuers, WebAuthn credential managers, and two dozen other beans devtown doesn't need. Quarkus CDI validation failed immediately: `UnsatisfiedResolutionException` for `List<ProvisioningFlowProvider>`, a type devtown has no reason to implement.

The fix was surgical. `DevtownOAuthBeans` produces exactly two beans: `OAuthTokenManagerCore` (with a no-op token refresh client and a no-op event listener) and `ServiceConnectionProviderCore` (with a hardcoded GitHub scope registry). No authentication router, no provisioning flows, no WebAuthn. The `@ApplicationScoped ServiceConnectionProvider` it produces displaces the `@DefaultBean NoOpServiceConnectionProvider` through CDI priority, and the `OAuthGitHubTokenProvider` starts returning real tokens.

This is the platform's displacement pattern working as designed. Each layer adds what it needs and the `@DefaultBean` fallback activates only when nothing better is present. But pulling in a module that produces 30 beans to activate one is the wrong lever — targeted producers keep the dependency surface clean.

The JPA token store entities need the Hibernate packages list updated and a Flyway migration location added. Both are single-line changes in `application.properties`. The tokens persist to the default datasource alongside work items — no new database, no new schema management.
