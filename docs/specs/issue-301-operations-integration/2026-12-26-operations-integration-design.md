# Operations & Integration — Design Spec

**Issue:** #301 — Operations & Integration
**Branch:** `issue-301-operations-integration`
**Scale:** M | **Complexity:** Med

## Goal

Adopt four platform infrastructure capabilities that make merge operations
safer, replace ad-hoc integration patterns, and add notification delivery:
confirmation gates, notification pipeline, OAuth via ServiceConnectionProvider,
and pages-auth credential management UI.

## Architecture Overview

Four independent adoption areas, each wiring existing platform capabilities
into devtown's application layer. No new platform-level abstractions — this
is integration work.

```
┌─────────────────────────────────────────────────────────┐
│ devtown application layer                               │
│                                                         │
│  ┌──────────────┐  ┌──────────────┐  ┌───────────────┐  │
│  │ Merge Safety  │  │ Notifications│  │ GitHub OAuth   │  │
│  │ Gates         │  │ Bridge       │  │ Token Provider │  │
│  │               │  │              │  │                │  │
│  │ @Requires     │  │ CDI events → │  │ OAuth → App →  │  │
│  │ Confirmation  │  │ Subscription │  │ PAT fallback   │  │
│  │ on 3 ops      │  │ Engine →     │  │                │  │
│  │               │  │ Push topics  │  │ 6 REST clients │  │
│  └──────────────┘  └──────────────┘  └───────────────┘  │
│                                                         │
│  ┌──────────────────────────────────────────────────┐   │
│  │ Settings UI — pages-auth components               │   │
│  │ PagesCredentialManagement + PagesProviderStatusRow │   │
│  └──────────────────────────────────────────────────┘   │
│                                                         │
│  ════════════ platform boundary ════════════════════     │
│                                                         │
│  casehub-platform: @RequiresConfirmation interceptor    │
│  casehub-platform: SubscriptionEngine, Dispatcher       │
│  casehub-platform: ServiceConnectionProvider (OAuth)    │
│  casehub-pages:    pages-auth components                │
└─────────────────────────────────────────────────────────┘
```

## 1. Merge Safety Gates

### What changes

Annotate three destructive operations with `@RequiresConfirmation`. The
platform interceptor blocks on a virtual thread until a human confirms
or denies. Fail-closed: if no `OperationConfirmationProvider` is installed,
a `ConfirmationRequiredException` prevents the operation.

### Operations gated

| Operation | Location | Summary template |
|-----------|----------|-----------------|
| Merge to protected branch | `MergeQueueService.executeMerge(...)` | `"Merge PR #${prNumber} to ${targetBranch}"` |
| Force-push | `GitHubGitApi` call site in merge queue | `"Force-push to ${branch} in ${repo}"` |
| Branch delete | `GitHubGitApi` call site in merge queue | `"Delete branch ${branchName} in ${repo}"` |

### OperationConfirmationProvider

Create `WorkItemConfirmationProvider` in `app/` that delegates to the
existing HITL work item pattern:

1. Creates a work item with the operation descriptor as context
2. Blocks (virtual thread) until the work item is completed or expires
3. Maps work item outcome to `ConfirmationResult.CONFIRMED` / `DENIED`

For testing: use platform's `TestOperationConfirmationProvider` (auto-confirms)
in `@QuarkusTest` profiles.

### Dependency

Add `casehub-platform-confirmation` to `app/pom.xml`.

## 2. Status Notifications

### What changes

Wire the platform notification pipeline so that outcome events (SLA breach,
review completion, merge result) are delivered as in-app notifications via
the push protocol built in #300.

### Event registration

Register four event types with `EventTypeRegistry` at startup via a
`@Startup` CDI bean:

| Event type key | CDI source event | Description |
|---------------|-----------------|-------------|
| `devtown.sla.breach` | `SlaBreachEvent` | Merge queue SLA breach |
| `devtown.review.completed` | Review lifecycle event | Review completed with outcome |
| `devtown.merge.success` | Merge queue event | PR merged successfully |
| `devtown.merge.failure` | Merge queue event | Merge failed |

### Notification bridge

`DevtownNotificationBridge` — a CDI bean that:
1. `@Observes` the four CDI events listed above
2. Converts each to a `SubscriptionEngine`-compatible event envelope
3. Publishes to the subscription engine for matching and dispatch

### Delivery channel

`PushNotificationDeliverer` implements `NotificationDeliverer` SPI:
- Receives matched notifications from the dispatcher
- Publishes to push protocol topic `notifications:{tenancyId}:{actorId}`
- Uses the existing `InMemoryEventStore` from #300

Digest batching deferred — initial delivery is immediate.

### Dependency

Add `casehub-platform-notification` and `casehub-connectors-notification-bridge`
to `app/pom.xml`.

## 3. GitHub API Modernisation

### What changes

Add an OAuth tier to `GitHubTokenProvider` resolution. When a user has
connected their GitHub account via OAuth, their personal access token is
used (with transparent refresh). When no OAuth connection exists, the
existing App JWT or PAT fallback chain applies.

### Token resolution order

```
1. ServiceConnectionProvider.getAccessToken(actorId, "github", tenancyId)
   → if CONNECTED, return OAuth token
2. AppTokenProvider (GitHub App JWT)
   → if configured, return app installation token
3. PatTokenProvider (static PAT)
   → if configured, return PAT
4. throw — no token available
```

### Implementation

- Create `OAuthGitHubTokenProvider` that wraps `ServiceConnectionProvider`
- Modify `GitHubTokenProviderProducer` to try OAuth first, then existing
  providers
- Add `@RequiresScopes(provider="github", scopes={"repo", "read:org"})`
  on `MergeQueueService` and `GitHubPrDiffClient` (the primary consumers)
- The 6 REST client interfaces remain unchanged —
  `GitHubAuthHeadersFactory` still delegates to `GitHubTokenProvider`

### Configuration

```properties
casehub.authn.social.github.client-id=${GITHUB_CLIENT_ID}
casehub.authn.social.github.client-secret=${GITHUB_CLIENT_SECRET}
casehub.authn.social.github.redirect-uri=${BASE_URL}/auth/github/callback
```

### Dependency

Add `casehub-platform-authn-social-core` to `github/pom.xml` (for
`@RequiresScopes`) and `casehub-platform-authn-social-jpa` to
`app/pom.xml` (for the JPA-backed connection store).

## 4. GitHub Auth UI

### What changes

Add a settings page to the devtown webui that hosts `pages-auth` components
for GitHub OAuth connection management.

### Components used

| Component | Purpose |
|-----------|---------|
| `PagesCredentialManagement` | List and manage connected accounts |
| `PagesProviderStatusRow` | Show GitHub connection status |
| `PagesConnectButton` | Initiate OAuth flow |
| `OAuthFlowController` | Orchestrate the OAuth redirect/callback |

### Implementation

- Add `@casehubio/pages-auth` to `package.json` dependencies
- Create `settings-connections.ts` — Lit component hosting the auth components,
  configured for the GitHub provider
- Add `/settings/connections` route to the site definition (`review.ts`)
- Configure `OAuthFlowController` with the GitHub provider brand and
  redirect URI

### Auth flow

1. User navigates to Settings → Connections
2. Clicks `PagesConnectButton` for GitHub
3. `OAuthFlowController` redirects to GitHub OAuth authorize URL
4. GitHub redirects back with auth code
5. Backend exchanges code for access token via `ServiceConnectionProvider`
6. `PagesProviderStatusRow` updates to show CONNECTED status

## Testing Strategy

| Area | Test type | What to verify |
|------|-----------|---------------|
| Confirmation gates | Unit test with `TestOperationConfirmationProvider` | Annotated methods block; auto-confirm proceeds; denial throws |
| Notification bridge | Unit test with mock `SubscriptionEngine` | CDI events converted and published correctly |
| Push delivery | Unit test with mock push store | Notifications delivered to correct topics |
| OAuth token provider | Unit test with mock `ServiceConnectionProvider` | Fallback chain: OAuth → App → PAT |
| Token resolution | Unit test | Missing OAuth gracefully falls back; expired token refreshes |
| Settings UI | Dev mode manual verification | Connect button triggers OAuth; status updates on connection |

## Data flow

```
Merge operation
  → @RequiresConfirmation interceptor
  → WorkItemConfirmationProvider.confirm()
  → HITL work item created
  → human confirms/denies
  → operation proceeds or throws

CDI event (SLA breach, review complete, merge result)
  → DevtownNotificationBridge @Observes
  → SubscriptionEngine.publish()
  → NotificationDispatcher pipeline
  → PushNotificationDeliverer
  → push topic notifications:{tenancyId}:{actorId}
  → workbench receives via push subscription

GitHub API call
  → GitHubAuthHeadersFactory.getToken()
  → GitHubTokenProviderProducer resolution chain
  → OAuthGitHubTokenProvider (try ServiceConnectionProvider)
  → AppTokenProvider fallback
  → PatTokenProvider fallback
  → Authorization header set
```

## Out of scope

- Email or webhook notification channels (future channel SPIs)
- Digest batching (future `DigestBuffer` configuration)
- Multi-provider OAuth (only GitHub for now)
- Full lifecycle event notifications (only outcome events)
- Passkey/WebAuthn authentication (pages-auth supports it, but not needed)

## References

- `MergeQueueService.java` — merge queue orchestrator (495 lines)
- `MergeQueueSlaBreachObserver.java` — existing SLA breach CDI observer
- `GitHubAuthHeadersFactory.java` — current auth header factory
- `GitHubTokenProvider.java` — token provider interface
- `GitHubTokenProviderProducer.java` — PAT/App selection logic
- `PushBroadcastObserver.java` — push protocol infrastructure from #300
- `pages-auth` package — OAuth UI components (dist-only)
- Platform `@RequiresConfirmation` — confirmation interceptor annotation
- Platform `SubscriptionEngine` — notification pattern matching
- Platform `ServiceConnectionProvider` — OAuth token lifecycle
- `parent/docs/audit/2026-12-25-devtown-audit.md` §3.2 — audit findings
- `docs/plans/2026-12-25-platform-adoption-roadmap.md` Epic 4 — roadmap
