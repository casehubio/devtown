package io.casehub.devtown.review.narrative;

import io.casehub.agency.perception.narrative.DecisionSignal;
import io.casehub.agency.perception.narrative.RoutingDecision;
import io.casehub.agency.perception.narrative.CbrRetrieval;
import io.casehub.agency.perception.narrative.TrustAssessment;
import io.casehub.agency.summarisation.EventStreamBus;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewSignalEmitterTest {

    @Test
    void emitsRoutingDecisionSignal() {
        var bus = new EventStreamBus<DecisionSignal>();
        var captured = new ArrayList<DecisionSignal>();
        bus.subscribe(e -> true, e -> captured.add(e.payload()));

        var emitter = new ReviewSignalEmitter(bus);
        emitter.emitRouting("case-1", "security-review",
            "agent-1", List.of("agent-1", "agent-2"), 0.85, "highest trust score");

        assertThat(captured).hasSize(1);
        assertThat(captured.get(0)).isInstanceOf(RoutingDecision.class);
        var routing = (RoutingDecision) captured.get(0);
        assertThat(routing.selectedAgentId()).isEqualTo("agent-1");
        assertThat(routing.score()).isEqualTo(0.85);
        assertThat(routing.reason()).isEqualTo("highest trust score");
    }

    @Test
    void emitsCbrRetrievalSignal() {
        var bus = new EventStreamBus<DecisionSignal>();
        var captured = new ArrayList<DecisionSignal>();
        bus.subscribe(e -> true, e -> captured.add(e.payload()));

        var emitter = new ReviewSignalEmitter(bus);
        emitter.emitCbrRetrieval("case-1", "reviewer-match",
            5, 0.92, "APPROVED", "pr-review");

        assertThat(captured).hasSize(1);
        assertThat(captured.get(0)).isInstanceOf(CbrRetrieval.class);
    }

    @Test
    void emitsTrustAssessmentSignal() {
        var bus = new EventStreamBus<DecisionSignal>();
        var captured = new ArrayList<DecisionSignal>();
        bus.subscribe(e -> true, e -> captured.add(e.payload()));

        var emitter = new ReviewSignalEmitter(bus);
        emitter.emitTrustAssessment("case-1", "trust-check",
            "agent-1", 0.78, 0.5, true);

        assertThat(captured).hasSize(1);
        assertThat(captured.get(0)).isInstanceOf(TrustAssessment.class);
        var trust = (TrustAssessment) captured.get(0);
        assertThat(trust.passed()).isTrue();
    }
}
