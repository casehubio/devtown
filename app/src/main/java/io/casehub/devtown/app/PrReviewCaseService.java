package io.casehub.devtown.app;

import io.casehub.devtown.app.mcp.PrReviewCaseTracker;
import io.casehub.devtown.domain.CiStatusClient;
import io.casehub.devtown.domain.CombinedCiStatus;
import io.casehub.devtown.domain.cbr.PrFeatureVector;
import io.casehub.devtown.domain.preferences.PrReviewPreferenceKeys;
import io.casehub.devtown.domain.queue.MergeQueuePreferenceKeys;
import io.casehub.devtown.domain.sla.SlaEstimator;
import io.casehub.devtown.domain.sla.SlaPreferenceKeys;
import io.casehub.devtown.review.LifecycleResult;
import io.casehub.devtown.review.PrClosePayload;
import io.casehub.devtown.review.PrLifecycleEvent;
import io.casehub.devtown.review.PrPayload;
import io.casehub.devtown.domain.ReviewDomain;
import io.casehub.devtown.review.PrReviewApplicationService;
import io.casehub.engine.common.internal.model.PlanItemRecord;
import io.casehub.engine.common.spi.PlanModelStore;
import io.casehub.devtown.review.PrReviewOutcome;
import io.casehub.devtown.review.SupersedeResult;
import io.casehub.platform.api.identity.CurrentPrincipal;
import io.casehub.platform.api.path.Path;
import io.casehub.platform.api.preferences.PreferenceProvider;
import io.casehub.platform.api.preferences.Preferences;
import io.casehub.platform.api.preferences.SettingsScope;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@ApplicationScoped
@Alternative
@Priority(2)
public class PrReviewCaseService implements PrReviewApplicationService {

    private static final String VERDICT_CASE_OPENED = "case-opened";

    @Inject
    PrReviewCaseHub caseHub;

    @Inject
    CaseMemoryRecaller memoryRecaller;

    @Inject
    FeatureVectorEmitter featureVectorEmitter;

    @Inject
    PrReviewCaseTracker caseTracker;

    @Inject
    CurrentPrincipal principal;

    @Inject
    CiStatusClient ciStatusClient;
    @Inject
    PlanModelStore planItemStore;

    @Inject
    io.casehub.devtown.review.reflex.ReviewReflexService reviewReflexService;


    @Inject
    PreferenceProvider preferenceProvider;

    @ConfigProperty(name = "devtown.ci.mode", defaultValue = "external")
    String ciMode;
    @Inject
    jakarta.enterprise.event.Event<io.casehub.devtown.review.BootstrapContributorEvent> bootstrapContributorEvent;

    @Inject jakarta.enterprise.event.Event<io.casehub.devtown.review.PrLifecycleEvent.Merged> mergedEvent;
    @Inject jakarta.enterprise.event.Event<io.casehub.devtown.review.PrLifecycleEvent.Rejected> rejectedEvent;
    @Inject jakarta.enterprise.event.Event<io.casehub.devtown.review.PrLifecycleEvent.ChangesRequested> changesRequestedEvent;
    @Inject
    io.casehub.devtown.review.sla.SlaCalibrationStore slaCalibrationStore;
    @Inject
    io.casehub.work.api.spi.WorkItemStore workItemStore;
    @Inject
    io.casehub.work.api.spi.WorkItemOperations workItemOperations;


    @Override
    public PrReviewOutcome startReview(PrPayload pr) {
        return startReview(pr, Map.of());
    }

    @Override
    public PrReviewOutcome startReview(PrPayload pr, Map<String, Object> additionalContext) {
        var existing = caseTracker.findActiveCaseByPr(pr.repo(), pr.prNumber());
        if (existing.isPresent()) {
            revisePr(pr.repo(), pr.prNumber(), pr.headSha(), pr.linesChanged());
            return new PrReviewOutcome(VERDICT_CASE_OPENED, List.of(), null);
        }

        bootstrapContributorEvent.fireAsync(
            new io.casehub.devtown.review.BootstrapContributorEvent(
                pr.contributor(), pr.contributorNumericId(), pr.repo()));

        var memoryContext = memoryRecaller.recall(pr);

        Preferences prefs = preferenceProvider.resolve(
                SettingsScope.of("casehubio", Path.parse("casehubio/devtown/pr-review")));
        Preferences mergeQueuePrefs = preferenceProvider.resolve(
                SettingsScope.of("casehubio", Path.parse("casehubio/devtown/merge-queue")));

        var policy = Map.<String, Object>of(
                "humanApprovalThreshold", prefs.getOrDefault(PrReviewPreferenceKeys.HUMAN_APPROVAL_THRESHOLD).value(),
                "securityReviewRequired", prefs.getOrDefault(PrReviewPreferenceKeys.SECURITY_REVIEW_REQUIRED).value(),
                "requireSeniorApproval", prefs.getOrDefault(PrReviewPreferenceKeys.REQUIRE_SENIOR_APPROVAL).value(),
                "mergeQueueEnabled", mergeQueuePrefs.getOrDefault(MergeQueuePreferenceKeys.ENABLED).value()
                                           );
        var prContext = new LinkedHashMap<String, Object>(Map.of(
                "id", String.valueOf(pr.prNumber()),
                "repo", pr.repo(),
                "linesChanged", pr.linesChanged(),
                "baseRef", pr.baseRef(),
                "headSha", pr.headSha(),
                "contributor", pr.contributor(),
                "changedPaths", pr.changedPaths()
                                                                ));
        var initialContext = new HashMap<String, Object>();
        initialContext.put("pr", prContext);
        initialContext.put("policy", policy);
        initialContext.put("memory", memoryContext.toContextMap());
        var slaEstimate = SlaEstimator.estimate(memoryContext.precedents());
        slaEstimate.ifPresent(estimate ->
                initialContext.put("slaEstimate", estimate.toContextMap()));
        slaEstimate.ifPresent(estimate -> {
            boolean overrideEnabled = prefs.getOrDefault(SlaPreferenceKeys.OVERRIDE_ENABLED).value();
            int minPrecedents = prefs.getOrDefault(SlaPreferenceKeys.OVERRIDE_MIN_PRECEDENTS).value();
            if (overrideEnabled && estimate.overall().sampleCount() >= minPrecedents) {
                initialContext.put("slaOverride", Map.of(
                        "medianSeconds", estimate.overall().median().toSeconds(),
                        "precedentCount", estimate.overall().sampleCount(),
                        "active", true));
            }
        });
        if ("external".equals(ciMode)) {
            initialContext.put("ci", Map.of("status", "pending"));
        }
        initialContext.putAll(additionalContext);

        UUID caseId = caseHub.startCase(initialContext);

        slaEstimate.ifPresent(estimate -> {
            java.time.Instant now = java.time.Instant.now();
            String scopePath = "casehubio/devtown/pr-review";
            var records = new java.util.ArrayList<io.casehub.devtown.review.sla.SlaCalibrationRecord>();
            records.add(new io.casehub.devtown.review.sla.SlaCalibrationRecord(
                    UUID.randomUUID(), "pr-review", scopePath,
                    estimate.overall().median(), estimate.overall().min(), estimate.overall().max(),
                    estimate.overall().sampleCount(), caseId, now));
            estimate.capabilityBreakdown().forEach((cap, stats) ->
                records.add(new io.casehub.devtown.review.sla.SlaCalibrationRecord(
                    UUID.randomUUID(), cap, scopePath,
                    stats.median(), stats.min(), stats.max(),
                    stats.sampleCount(), caseId, now)));
            slaCalibrationStore.saveAll(records);
        });

        var vector = PrFeatureVector.from(
                pr.repo(), pr.prNumber(), pr.contributor(), pr.linesChanged(), pr.changedPaths());
        featureVectorEmitter.emit(caseId, principal.tenancyId(), vector);

        caseTracker.register(caseId, principal.tenancyId(), pr);
        return new PrReviewOutcome(VERDICT_CASE_OPENED, List.of(), caseId);
    }

    @Override
    public LifecycleResult revisePr(String repo, int prNumber, String newHeadSha, int linesChanged) {
        var active = caseTracker.findActiveCaseByPr(repo, prNumber);
        if (active.isEmpty()) return LifecycleResult.NO_ACTIVE_CASE;

        UUID caseId = active.get().caseId();

        // Signal ordering contract: metadata BEFORE invalidation.
        // initial-analysis binding fires on .codeAnalysis == null and reads pr.headSha as input.
        caseHub.signal(caseId, "pr.headSha", newHeadSha);
        caseHub.signal(caseId, "pr.linesChanged", linesChanged);

        // Invalidate stale analysis — triggers binding re-evaluation.
        // Human approvals are preserved (explicit policy — see spec §14).
        caseHub.signal(caseId, "codeAnalysis", null);
        caseHub.signal(caseId, "securityReview", null);
        caseHub.signal(caseId, "architectureReview", null);
        caseHub.signal(caseId, "styleCheck", null);
        caseHub.signal(caseId, "testCoverage", null);
        caseHub.signal(caseId, "performanceAnalysis", null);
        caseHub.signal(caseId, "slaEstimate", null);

        if ("external".equals(ciMode)) {
            caseHub.signal(caseId, "ci", Map.of("status", "pending"));
        } else {
            caseHub.signal(caseId, "ci", null);
        }
        caseTracker.updateHeadSha(caseId, newHeadSha);

        return LifecycleResult.UPDATED;
    }

    @Override
    public LifecycleResult closePr(PrClosePayload close) {
        var active = caseTracker.findActiveCaseByPr(close.repo(), close.prNumber());
        if (active.isEmpty()) {return LifecycleResult.NO_ACTIVE_CASE;}

        UUID   caseId        = active.get().caseId();
        String contributorId = "github-id:" + close.contributorNumericId();
        int    reviewRounds  = readReviewRounds(caseId);

        Set<String> domains = resolveActivatedDomains(caseId);
        if (close.merged()) {
            mergedEvent.fire(new PrLifecycleEvent.Merged(
                    close.repo(), close.prNumber(), contributorId, caseId, reviewRounds, domains));
        } else {
            rejectedEvent.fire(new PrLifecycleEvent.Rejected(
                    close.repo(), close.prNumber(), contributorId, caseId,
                    close.senderLogin(), close.senderNumericId(), close.senderType(), reviewRounds, domains));
        }

        caseHub.signal(caseId, "pr.status", close.merged() ? "merged" : "closed");
        return LifecycleResult.UPDATED;
    }

    @Override
    public LifecycleResult signalReviewSubmitted(io.casehub.devtown.review.PrReviewSubmission review) {
        var active = caseTracker.findActiveCaseByPr(review.repo(), review.prNumber());
        if (active.isEmpty()) {return LifecycleResult.NO_ACTIVE_CASE;}

        UUID caseId = active.get().caseId();

        var reflexResult = reviewReflexService.tryDispatch(review.body(), review.contributorLogin());
        if (reflexResult.isPresent()) {
            reflexResult.get().forEach((key, value) -> caseHub.signal(caseId, key, value));
            return LifecycleResult.UPDATED;
        }

        if ("approved".equals(review.reviewState())) {
            caseHub.signal(caseId, "externalApprovals.github." + review.reviewId(),
                           java.time.Instant.now().toString());

            completeMatchingWorkItems(caseId, review.contributorLogin());
            return LifecycleResult.UPDATED;
        }

        if ("changes_requested".equals(review.reviewState())) {
            caseHub.signal(caseId, "review.changesRequestedReviews." + review.reviewId(),
                           java.time.Instant.now().toString());

            String contributorId = "github-id:" + review.contributorNumericId();
            Set<String> domains = resolveActivatedDomains(caseId);
            changesRequestedEvent.fire(new PrLifecycleEvent.ChangesRequested(
                    review.repo(), review.prNumber(), contributorId, caseId, domains));
            return LifecycleResult.UPDATED;
        }

        return LifecycleResult.UPDATED;
    }

    private void completeMatchingWorkItems(UUID caseId, String reviewer) {
        if (workItemStore == null) {return;}
        var activeItems = workItemStore.findByParentIdWithStatuses(caseId,
                                                                   java.util.List.of(io.casehub.work.api.WorkItemStatus.PENDING, io.casehub.work.api.WorkItemStatus.ASSIGNED));
        for (var wi : activeItems) {
            if (wi.types().contains("human-decision")) {
                workItemOperations.complete(wi.id(), reviewer, null, "APPROVED");
            }
        }
    }


    @SuppressWarnings("unchecked")
    private int readReviewRounds(UUID caseId) {
        Object reviewsObj = caseHub.query(caseId, "review.changesRequestedReviews");
        if (reviewsObj instanceof java.util.Map<?, ?> reviews) {
            return reviews.size();
        }
        return 0;
    }


    @Override
    public LifecycleResult signalCiStatus(String repo, int prNumber, String headSha, long suiteId, String conclusion) {
        var active = caseTracker.findActiveCaseByPr(repo, prNumber);
        if (active.isEmpty()) return LifecycleResult.NO_ACTIVE_CASE;

        UUID caseId = active.get().caseId();

        String currentSha = caseHub.query(caseId, "pr.headSha", String.class);
        if (!headSha.equals(currentSha)) return LifecycleResult.STALE_EVENT;

        caseHub.signal(caseId, "ci.suites." + suiteId, Map.of(
            "conclusion", conclusion,
            "completedAt", java.time.Instant.now().toString()
        ));

        String[] parts = repo.split("/");
        switch (ciStatusClient.getCombinedStatus(parts[0], parts[1], headSha)) {
            case CombinedCiStatus.Passing() -> caseHub.signal(caseId, "ci.status", "passing");
            case CombinedCiStatus.Failing(var summary) -> caseHub.signal(caseId, "ci.status", "failing");
            case CombinedCiStatus.Pending(var completed, var total) -> { }
            case CombinedCiStatus.Unavailable(var reason) -> { }
        }

        return LifecycleResult.UPDATED;
    }

    @Override
    public LifecycleResult signalCheckRun(String repo, int prNumber, String headSha, String checkName, String conclusion, Instant completedAt) {
        var active = caseTracker.findActiveCaseByPr(repo, prNumber);
        if (active.isEmpty()) return LifecycleResult.NO_ACTIVE_CASE;

        UUID caseId = active.get().caseId();

        String currentSha = caseHub.query(caseId, "pr.headSha", String.class);
        if (!headSha.equals(currentSha)) return LifecycleResult.STALE_EVENT;

        caseHub.signal(caseId, "ci.checks." + checkName, Map.of(
            "conclusion", conclusion,
            "completedAt", completedAt.toString()
        ));

        return LifecycleResult.UPDATED;
    }

    @Override
    public SupersedeResult supersedePr(String repo, int oldPrNumber, PrPayload replacement) {
        var active = caseTracker.findActiveCaseByPr(repo, oldPrNumber);
        if (active.isEmpty()) {return SupersedeResult.noActiveCase();}
        var oldCase = active.get();
        if (oldCase.status().isTerminal()) {
            return SupersedeResult.alreadyTerminal(oldCase.caseId());
        }

        PrReviewOutcome reviewOutcome = startReview(replacement);
        var             newCase       = caseTracker.findActiveCaseByPr(replacement.repo(), replacement.prNumber());
        if (newCase.isEmpty()) {return SupersedeResult.noActiveCase();}

        UUID newCaseId = newCase.get().caseId();
        caseHub.signal(oldCase.caseId(), "pr.status", "superseded");
        caseTracker.supersede(oldCase.caseId(), newCaseId);

        return new SupersedeResult(oldCase.caseId(), newCaseId, reviewOutcome);
    }


    private Set<String> resolveActivatedDomains(UUID caseId) {
        return planItemStore.findByCaseId(caseId, principal.tenancyId())
                            .stream()
                            .map(PlanItemRecord::capabilityName)
                            .filter(Objects::nonNull)
                            .filter(ReviewDomain.FINDINGS_CAPABILITIES::contains)
                            .collect(Collectors.toUnmodifiableSet());
    }
}
