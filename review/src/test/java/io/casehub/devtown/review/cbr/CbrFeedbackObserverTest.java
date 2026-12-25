package io.casehub.devtown.review.cbr;

import io.casehub.devtown.domain.memory.ReviewOutcome;
import io.casehub.devtown.review.PrPayload;
import io.casehub.devtown.review.ReviewCompletedEvent;
import io.casehub.neocortex.memory.cbr.CbrOutcome;
import io.casehub.neocortex.memory.cbr.CbrFilter;
import io.casehub.neocortex.memory.cbr.CbrRecordLifecycle;
import io.casehub.neocortex.memory.cbr.SupersessionStatus;
import io.casehub.neocortex.memory.MemoryDomain;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CbrFeedbackObserverTest {

    @Test
    void recordsOutcomeOnReviewCompleted() {
        var lifecycle = new RecordingLifecycle();
        var observer = new CbrFeedbackObserver(lifecycle);

        var caseId = UUID.randomUUID();
        var event = new ReviewCompletedEvent(
            caseId, "tenant-1", "security-review", "agent-1",
            ReviewOutcome.COMPLETED, "APPROVED",
            new PrPayload("repo", 1, "head", "main", 100, "dev", 1L, List.of()));

        observer.onReviewCompleted(event);

        assertThat(lifecycle.recorded).hasSize(1);
        var entry = lifecycle.recorded.get(0);
        assertThat(entry.caseId).isEqualTo(caseId.toString());
        assertThat(entry.outcome.result()).isEqualTo(CbrOutcome.Outcome.SUCCESS);
        assertThat(entry.outcome.detail()).isEqualTo("security-review:APPROVED");
        assertThat(entry.tenantId).isEqualTo("tenant-1");
    }

    @Test
    void recordsFailureForDeclinedReview() {
        var lifecycle = new RecordingLifecycle();
        var observer = new CbrFeedbackObserver(lifecycle);

        var caseId = UUID.randomUUID();
        var event = new ReviewCompletedEvent(
            caseId, "tenant-1", "style-check", "agent-2",
            ReviewOutcome.DECLINED, "REJECTED",
            new PrPayload("repo", 1, "head", "main", 100, "dev", 1L, List.of()));

        observer.onReviewCompleted(event);

        assertThat(lifecycle.recorded).hasSize(1);
        assertThat(lifecycle.recorded.get(0).outcome.result()).isEqualTo(CbrOutcome.Outcome.FAILURE);
    }

    record RecordedOutcome(String caseId, CbrOutcome outcome, String tenantId) {}

    static class RecordingLifecycle implements CbrRecordLifecycle {
        final List<RecordedOutcome> recorded = new ArrayList<>();

        @Override
        public void recordOutcome(String caseId, CbrOutcome outcome, String tenantId) {
            recorded.add(new RecordedOutcome(caseId, outcome, tenantId));
        }

        @Override public boolean supersede(String caseId, String supersedingCaseId, String reason, String tenantId) { return false; }
        @Override public boolean reinstate(String caseId, String tenantId) { return false; }
        @Override public SupersessionStatus getSupersessionStatus(String caseId, String tenantId) { return null; }
        @Override public List<SupersessionStatus> findSupersededCases(MemoryDomain domain, String tenantId) { return List.of(); }
        @Override public int supersedeMatching(MemoryDomain domain, String caseType, Map<String, CbrFilter> filters, String reason, String tenantId) { return 0; }
        @Override public int supersedeAll(Collection<String> caseIds, String reason, String tenantId) { return 0; }
        @Override public int reinstateMatching(MemoryDomain domain, String caseType, Map<String, CbrFilter> filters, String tenantId) { return 0; }
        @Override public int reinstateAll(Collection<String> caseIds, String tenantId) { return 0; }
    }
}
