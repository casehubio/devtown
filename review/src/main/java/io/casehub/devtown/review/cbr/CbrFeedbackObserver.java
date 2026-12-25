package io.casehub.devtown.review.cbr;

import io.casehub.devtown.review.ReviewCompletedEvent;
import io.casehub.neocortex.memory.cbr.CbrRecordLifecycle;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.inject.Inject;

@ApplicationScoped
public class CbrFeedbackObserver {

    private final CbrRecordLifecycle cbrLifecycle;

    @Inject
    public CbrFeedbackObserver(CbrRecordLifecycle cbrLifecycle) {
        this.cbrLifecycle = cbrLifecycle;
    }

    void onReviewCompleted(@ObservesAsync ReviewCompletedEvent event) {
        var outcome = OutcomeMapper.fromCapabilityResult(event.outcomeDetail(), event.capability());
        cbrLifecycle.recordOutcome(event.caseId().toString(), outcome, event.tenantId());
    }
}
