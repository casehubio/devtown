package io.casehub.devtown.app.push;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.casehub.api.model.coordination.TaskStatus;
import io.casehub.devtown.app.governance.MergeQueueStateEvent;
import io.casehub.engine.common.spi.event.CaseContextUpdatedEvent;
import io.casehub.engine.common.spi.event.CaseLifecycleEvent;
import io.casehub.engine.common.spi.event.PlanItemStateChangedEvent;
import io.casehub.ledger.core.event.TrustScoreActorUpdatedEvent;
import io.casehub.pages.push.EventBroadcaster;
import io.casehub.qhorus.api.message.CommitmentDeclinedEvent;
import io.casehub.qhorus.api.message.CommitmentExpiredEvent;
import io.casehub.work.api.WorkItemLifecycleEvent;
import io.casehub.work.api.WorkItemStatus;
import io.casehub.work.runtime.event.SlaBreachEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class PushBroadcastObserverTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private EventBroadcaster broadcaster;
    private PushBroadcastObserver observer;

    @BeforeEach
    void setUp() {
        broadcaster = mock(EventBroadcaster.class);
        observer = new PushBroadcastObserver();
        observer.broadcaster = broadcaster;
    }

    @Test
    void caseLifecycle_broadcastsToReviewStatusTopic() {
        var caseId = UUID.randomUUID();
        var event = CaseLifecycleEvent.of(
            caseId, "default", "COMPLETED", "CASE_STATE_CHANGED",
            "COMPLETED", "actor-1", "user", "trace-123");

        observer.onCaseLifecycle(event);

        var topicCaptor = ArgumentCaptor.forClass(String.class);
        var payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(broadcaster).broadcast(topicCaptor.capture(), payloadCaptor.capture());

        assertThat(topicCaptor.getValue()).isEqualTo("reviews:" + caseId + ":status");
        var json = payloadCaptor.getValue();
        assertThat(json).contains(caseId.toString());
        assertThat(json).contains("COMPLETED");
        assertThat(json).contains("CASE_STATE_CHANGED");
    }

    @Test
    void workItemLifecycle_broadcastsToGovernanceQueueTopic() {
        var workItemId = UUID.randomUUID();
        var event = mock(WorkItemLifecycleEvent.class);
        when(event.workItemId()).thenReturn(workItemId);
        when(event.status()).thenReturn(WorkItemStatus.COMPLETED);

        observer.onWorkItemLifecycle(event);

        var topicCaptor = ArgumentCaptor.forClass(String.class);
        var payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(broadcaster).broadcast(topicCaptor.capture(), payloadCaptor.capture());

        assertThat(topicCaptor.getValue()).isEqualTo("governance:queue");
        assertThat(payloadCaptor.getValue()).contains(workItemId.toString());
        assertThat(payloadCaptor.getValue()).contains("COMPLETED");
    }

    @Test
    void commitmentDeclined_broadcastsToGovernanceCommitmentsTopic() {
        var commitmentId = UUID.randomUUID();
        var event = mock(CommitmentDeclinedEvent.class);
        when(event.commitmentId()).thenReturn(commitmentId);

        observer.onCommitmentDeclined(event);

        var topicCaptor = ArgumentCaptor.forClass(String.class);
        var payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(broadcaster).broadcast(topicCaptor.capture(), payloadCaptor.capture());

        assertThat(topicCaptor.getValue()).isEqualTo("governance:commitments");
        assertThat(payloadCaptor.getValue()).contains(commitmentId.toString());
        assertThat(payloadCaptor.getValue()).contains("DECLINED");
    }

    @Test
    void commitmentExpired_broadcastsToGovernanceCommitmentsTopic() {
        var commitmentId = UUID.randomUUID();
        var event = mock(CommitmentExpiredEvent.class);
        when(event.commitmentId()).thenReturn(commitmentId);

        observer.onCommitmentExpired(event);

        var topicCaptor = ArgumentCaptor.forClass(String.class);
        var payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(broadcaster).broadcast(topicCaptor.capture(), payloadCaptor.capture());

        assertThat(topicCaptor.getValue()).isEqualTo("governance:commitments");
        assertThat(payloadCaptor.getValue()).contains(commitmentId.toString());
        assertThat(payloadCaptor.getValue()).contains("EXPIRED");
    }

    @Test
    void trustScoreUpdated_broadcastsToTrustActorScoreTopic() {
        var event = mock(TrustScoreActorUpdatedEvent.class);
        when(event.actorId()).thenReturn("reviewer-bot-1");

        observer.onTrustScoreUpdated(event);

        var topicCaptor = ArgumentCaptor.forClass(String.class);
        var payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(broadcaster).broadcast(topicCaptor.capture(), payloadCaptor.capture());

        assertThat(topicCaptor.getValue()).isEqualTo("trust:reviewer-bot-1:score");
        assertThat(payloadCaptor.getValue()).contains("reviewer-bot-1");
    }

    @Test
    void slaBreach_broadcastsToGovernanceSlaTopic() {
        var taskId = UUID.randomUUID();
        var event = mock(SlaBreachEvent.class, RETURNS_DEEP_STUBS);
        when(event.context().task().taskId()).thenReturn(taskId);
        when(event.context().breachType().name()).thenReturn("COMPLETION_OVERDUE");

        observer.onSlaBreach(event);

        var topicCaptor = ArgumentCaptor.forClass(String.class);
        var payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(broadcaster).broadcast(topicCaptor.capture(), payloadCaptor.capture());

        assertThat(topicCaptor.getValue()).isEqualTo("governance:sla");
        assertThat(payloadCaptor.getValue()).contains(taskId.toString());
        assertThat(payloadCaptor.getValue()).contains("COMPLETION_OVERDUE");
    }

    @Test
    void planItemChanged_broadcastsToGovernanceQueueTopic() {
        var caseId = UUID.randomUUID();
        var event = new PlanItemStateChangedEvent(
            caseId, "pi-style", "style-check",
            TaskStatus.RUNNING, TaskStatus.COMPLETED, "test-tenant");

        observer.onPlanItemChanged(event);

        var topicCaptor = ArgumentCaptor.forClass(String.class);
        var payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(broadcaster).broadcast(topicCaptor.capture(), payloadCaptor.capture());

        assertThat(topicCaptor.getValue()).isEqualTo("governance:queue");
        var json = payloadCaptor.getValue();
        assertThat(json).contains(caseId.toString());
        assertThat(json).contains("pi-style");
        assertThat(json).contains("style-check");
        assertThat(json).contains("RUNNING");
        assertThat(json).contains("COMPLETED");
    }

    @Test
    void planItemChanged_handlesNullPreviousStatus() {
        var caseId = UUID.randomUUID();
        var event = new PlanItemStateChangedEvent(
            caseId, "pi-new", "initial-analysis",
            null, TaskStatus.PENDING, "test-tenant");

        observer.onPlanItemChanged(event);

        var payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(broadcaster).broadcast(eq("governance:queue"), payloadCaptor.capture());

        var json = payloadCaptor.getValue();
        assertThat(json).contains("PENDING");
        assertThat(json).doesNotContain("\"previousStatus\":\"");
    }

    @Test
    void contextUpdated_broadcastsToReviewStatusTopic() {
        var caseId = UUID.randomUUID();
        var event = new CaseContextUpdatedEvent(caseId, "analysis", "test-tenant");

        observer.onContextUpdated(event);

        var topicCaptor = ArgumentCaptor.forClass(String.class);
        var payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(broadcaster).broadcast(topicCaptor.capture(), payloadCaptor.capture());

        assertThat(topicCaptor.getValue()).isEqualTo("reviews:" + caseId + ":status");
        assertThat(payloadCaptor.getValue()).contains(caseId.toString());
        assertThat(payloadCaptor.getValue()).contains("analysis");
    }

    @Test
    void mergeQueueEnqueue_broadcastsToGovernanceQueueTopic() {
        var event = MergeQueueStateEvent.enqueue("casehubio/devtown", 42);

        observer.onMergeQueueState(event);

        var topicCaptor = ArgumentCaptor.forClass(String.class);
        var payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(broadcaster).broadcast(topicCaptor.capture(), payloadCaptor.capture());

        assertThat(topicCaptor.getValue()).isEqualTo("governance:queue");
        var json = payloadCaptor.getValue();
        assertThat(json).contains("enqueue");
        assertThat(json).contains("casehubio/devtown");
        assertThat(json).contains("42");
    }
}
