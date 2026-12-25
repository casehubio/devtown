package io.casehub.devtown.review.narrative;

import io.casehub.agency.perception.narrative.DecisionSignal;
import io.casehub.agency.summarisation.EventStreamBus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RoutingExplanationServiceTest {

    private EventStreamBus<DecisionSignal> bus;
    private ReviewSignalEmitter emitter;
    private RoutingExplanationService service;

    @BeforeEach
    void setUp() {
        bus = new EventStreamBus<>();
        service = new RoutingExplanationService(bus);
        emitter = new ReviewSignalEmitter(bus);
    }

    @Test
    void collectsSignalsPerCase() {
        emitter.emitRouting("case-1", "review", "agent-1", List.of("agent-1"), 0.9, "best match");
        emitter.emitTrustAssessment("case-1", "trust", "agent-1", 0.78, 0.5, true);

        assertThat(service.getSignals("case-1")).hasSize(2);
        assertThat(service.getSignals("case-2")).isEmpty();
    }

    @Test
    void generatesSummaryFromSignals() {
        emitter.emitRouting("case-1", "security-review", "sec-agent", List.of("sec-agent", "other"), 0.85, "highest trust");
        emitter.emitCbrRetrieval("case-1", "reviewer-match", 5, 0.92, "APPROVED", "pr-review");

        var summary = service.getSummary("case-1");
        assertThat(summary).contains("Selected sec-agent");
        assertThat(summary).contains("security-review");
        assertThat(summary).contains("CBR retrieved 5");
    }

    @Test
    void emptyForUnknownCase() {
        assertThat(service.getSummary("unknown")).isEmpty();
    }

    @Test
    void evictRemovesSignals() {
        emitter.emitRouting("case-1", "review", "agent-1", List.of("agent-1"), 0.9, null);
        assertThat(service.getSignals("case-1")).hasSize(1);

        service.evict("case-1");
        assertThat(service.getSignals("case-1")).isEmpty();
    }
}
