package io.casehub.devtown.app.push;

import io.casehub.engine.common.spi.event.CaseLifecycleEvent;
import io.casehub.pages.push.EventStore;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@QuarkusTest
class PushBroadcastIntegrationTest {

    @Inject
    Event<CaseLifecycleEvent> caseLifecycleEvents;

    @Inject
    EventStore eventStore;

    @Test
    void caseLifecycleEvent_persistsInPushEventStore() {
        var caseId = UUID.randomUUID();
        var event = CaseLifecycleEvent.of(
            caseId, "default", "COMPLETED", "CASE_STATE_CHANGED",
            "COMPLETED", "actor-1", "user", "trace-123");

        caseLifecycleEvents.fireAsync(event);

        var topic = "reviews:" + caseId + ":status";
        await().atMost(5, SECONDS).untilAsserted(() -> {
            var stored = eventStore.replay(topic, 0, 10);
            assertThat(stored).hasSize(1);
            assertThat(stored.get(0).payloadJson()).contains(caseId.toString());
            assertThat(stored.get(0).payloadJson()).contains("COMPLETED");
        });
    }
}
