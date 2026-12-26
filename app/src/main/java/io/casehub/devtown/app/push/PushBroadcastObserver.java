package io.casehub.devtown.app.push;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.casehub.devtown.app.governance.MergeQueueStateEvent;
import io.casehub.engine.common.spi.event.CaseContextUpdatedEvent;
import io.casehub.engine.common.spi.event.CaseLifecycleEvent;
import io.casehub.engine.common.spi.event.PlanItemStateChangedEvent;
import io.casehub.ledger.core.event.TrustScoreActorUpdatedEvent;
import io.casehub.pages.push.EventBroadcaster;
import io.casehub.qhorus.api.message.CommitmentDeclinedEvent;
import io.casehub.qhorus.api.message.CommitmentExpiredEvent;
import io.casehub.work.api.WorkItemLifecycleEvent;
import io.casehub.work.runtime.event.SlaBreachEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.LinkedHashMap;
import java.util.Map;

@ApplicationScoped
public class PushBroadcastObserver {

    private static final Logger LOG = Logger.getLogger(PushBroadcastObserver.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Inject
    EventBroadcaster broadcaster;

    void onCaseLifecycle(@ObservesAsync CaseLifecycleEvent event) {
        broadcastJson("reviews:" + event.caseId() + ":status",
            Map.of("caseId", event.caseId().toString(),
                   "status", event.caseStatus(),
                   "eventType", event.eventType()));
    }

    void onWorkItemLifecycle(@ObservesAsync WorkItemLifecycleEvent event) {
        broadcastJson("governance:queue",
            Map.of("workItemId", event.workItemId().toString(),
                   "status", event.status().name()));
    }

    void onCommitmentDeclined(@ObservesAsync CommitmentDeclinedEvent event) {
        broadcastJson("governance:commitments",
            Map.of("commitmentId", event.commitmentId().toString(),
                   "status", "DECLINED"));
    }

    void onCommitmentExpired(@ObservesAsync CommitmentExpiredEvent event) {
        broadcastJson("governance:commitments",
            Map.of("commitmentId", event.commitmentId().toString(),
                   "status", "EXPIRED"));
    }

    void onTrustScoreUpdated(@ObservesAsync TrustScoreActorUpdatedEvent event) {
        broadcastJson("trust:" + event.actorId() + ":score",
            Map.of("actorId", event.actorId()));
    }

    void onSlaBreach(@ObservesAsync SlaBreachEvent event) {
        broadcastJson("governance:sla",
            Map.of("taskId", event.context().task().taskId().toString(),
                   "breachType", event.context().breachType().name()));
    }

    void onPlanItemChanged(@ObservesAsync PlanItemStateChangedEvent event) {
        var payload = new LinkedHashMap<String, Object>();
        payload.put("caseId", event.caseId().toString());
        payload.put("planItemId", event.planItemId());
        payload.put("bindingName", event.bindingName());
        payload.put("previousStatus", event.previousStatus() != null
            ? event.previousStatus().name() : null);
        payload.put("newStatus", event.newStatus().name());
        broadcastJson("governance:queue", payload);
    }

    void onContextUpdated(@ObservesAsync CaseContextUpdatedEvent event) {
        broadcastJson("reviews:" + event.caseId() + ":status",
            Map.of("caseId", event.caseId().toString(),
                   "changedLayer", event.changedLayer()));
    }

    void onMergeQueueState(@ObservesAsync MergeQueueStateEvent event) {
        var payload = new LinkedHashMap<String, Object>();
        payload.put("action", event.action());
        payload.put("repository", event.repository());
        payload.put("prNumber", event.prNumber());
        payload.put("batchId", event.batchId());
        broadcastJson("governance:queue", payload);
    }

    private void broadcastJson(String topic, Object payload) {
        try {
            broadcaster.broadcast(topic, MAPPER.writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            LOG.warnf("Failed to serialize push event for topic %s", topic, e);
        }
    }
}
