package io.casehub.devtown.app;

import io.casehub.devtown.app.mcp.PrReviewCaseTracker;
import io.casehub.devtown.review.LifecycleResult;
import io.casehub.devtown.review.PrPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PrReviewCaseServiceLifecycleTest {

    private PrReviewCaseTracker tracker;
    private PrReviewCaseHub caseHub;
    private PrReviewCaseService service;
    private UUID caseId;

    @BeforeEach
    void setUp() {
        tracker = new PrReviewCaseTracker();
        caseId  = UUID.randomUUID();

        var payload = new PrPayload("casehubio/devtown", 42, "oldsha", "main", 100, "octocat", 0L, List.of());
        tracker.register(caseId, "default", payload);

        caseHub = mock(PrReviewCaseHub.class);

        var principal = mock(io.casehub.platform.api.identity.CurrentPrincipal.class);
        when(principal.tenancyId()).thenReturn("test-tenant");

        var planItemStore = mock(io.casehub.engine.common.spi.PlanModelStore.class);
        when(planItemStore.findByCaseId(any(), any())).thenReturn(List.of());

        service                       = new PrReviewCaseService();
        service.caseHub               = caseHub;
        service.caseTracker           = tracker;
        service.principal             = principal;
        service.planItemStore         = planItemStore;
        service.mergedEvent           = mock(jakarta.enterprise.event.Event.class);
        service.rejectedEvent         = mock(jakarta.enterprise.event.Event.class);
        service.changesRequestedEvent = mock(jakarta.enterprise.event.Event.class);
    }

    @Test
    void revisePr_signalsMetadataBeforeInvalidation() {
        service.revisePr("casehubio/devtown", 42, "newsha", 200);

        InOrder inOrder = inOrder(caseHub);
        inOrder.verify(caseHub).signal(eq(caseId), eq("pr.headSha"), eq("newsha"));
        inOrder.verify(caseHub).signal(eq(caseId), eq("pr.linesChanged"), eq(200));
        inOrder.verify(caseHub).signal(eq(caseId), eq("codeAnalysis"), isNull());
    }

    @Test
    void revisePr_nullsAllAnalysisFields() {
        service.revisePr("casehubio/devtown", 42, "newsha", 200);

        verify(caseHub).signal(caseId, "codeAnalysis", null);
        verify(caseHub).signal(caseId, "securityReview", null);
        verify(caseHub).signal(caseId, "architectureReview", null);
        verify(caseHub).signal(caseId, "styleCheck", null);
        verify(caseHub).signal(caseId, "testCoverage", null);
        verify(caseHub).signal(caseId, "performanceAnalysis", null);
    }

    @Test
    void revisePr_doesNotNullHumanApproval() {
        service.revisePr("casehubio/devtown", 42, "newsha", 200);

        verify(caseHub, never()).signal(eq(caseId), eq("humanApproval"), any());
    }

    @Test
    void revisePr_returnsUpdated_whenCaseExists() {
        var result = service.revisePr("casehubio/devtown", 42, "newsha", 200);
        assertThat(result).isEqualTo(LifecycleResult.UPDATED);
    }

    @Test
    void revisePr_returnsNoActiveCase_whenNoCaseExists() {
        var result = service.revisePr("casehubio/other", 99, "sha", 10);
        assertThat(result).isEqualTo(LifecycleResult.NO_ACTIVE_CASE);
    }

    @Test
    void closePr_notMerged_signalsClosedStatus() {
        service.closePr(new io.casehub.devtown.review.PrClosePayload("casehubio/devtown", 42, false, "octocat", 0L, "octocat", 0L, "User"));

        verify(caseHub).signal(caseId, "pr.status", "closed");
    }

    @Test
    void closePr_merged_signalsMergedStatus() {
        service.closePr(new io.casehub.devtown.review.PrClosePayload("casehubio/devtown", 42, true, "octocat", 0L, "octocat", 0L, "User"));

        verify(caseHub).signal(caseId, "pr.status", "merged");
    }

    @Test
    void closePr_returnsNoActiveCase_whenNoCaseExists() {
        var result = service.closePr(new io.casehub.devtown.review.PrClosePayload("casehubio/other", 99, false, "octocat", 0L, "octocat", 0L, "User"));
        assertThat(result).isEqualTo(LifecycleResult.NO_ACTIVE_CASE);
    }

    @Test
    void startReview_existingCase_delegatesToRevisePr() {
        service.startReview(new PrPayload("casehubio/devtown", 42, "newsha", "main", 200, "octocat", 0L, List.of()));

        verify(caseHub).signal(eq(caseId), eq("pr.headSha"), eq("newsha"));
        verify(caseHub, never()).startCase(any());
    }

    @Test
    void revisePr_externalMode_resetsCiToPending() {
        service.ciMode = "external";
        service.revisePr("casehubio/devtown", 42, "newsha", 200);

        verify(caseHub).signal(eq(caseId), eq("ci"), eq(Map.of("status", "pending")));
    }

    @Test
    void revisePr_dispatchedMode_nullsCi() {
        service.ciMode = "dispatched";
        service.revisePr("casehubio/devtown", 42, "newsha", 200);

        verify(caseHub).signal(eq(caseId), eq("ci"), isNull());
    }

    @Test
    void revisePr_updatesTrackerHeadSha() {
        service.ciMode = "external";
        service.revisePr("casehubio/devtown", 42, "newsha", 200);

        assertThat(tracker.getCase(caseId).payload().headSha()).isEqualTo("newsha");
    }

    @Test
    void revisePr_ciInvalidation_afterAnalysisInvalidation() {
        service.ciMode = "external";
        service.revisePr("casehubio/devtown", 42, "newsha", 200);

        InOrder inOrder = inOrder(caseHub);
        inOrder.verify(caseHub).signal(eq(caseId), eq("performanceAnalysis"), isNull());
        inOrder.verify(caseHub).signal(eq(caseId), eq("ci"), eq(Map.of("status", "pending")));
    }
}
