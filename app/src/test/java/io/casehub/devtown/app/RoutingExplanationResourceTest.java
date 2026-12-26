package io.casehub.devtown.app;

import io.casehub.agency.perception.narrative.CbrRetrieval;
import io.casehub.agency.perception.narrative.DecisionSignal;
import io.casehub.agency.perception.narrative.RoutingDecision;
import io.casehub.agency.perception.narrative.TrustAssessment;
import io.casehub.devtown.review.narrative.RoutingExplanationService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RoutingExplanationResourceTest {

    @Test
    void getExplanation_returnsFullSignalData() {
        var service = mock(RoutingExplanationService.class);
        var resource = new RoutingExplanationResource();
        resource.explanationService = service;

        var caseId = "case-123";
        var now = Instant.now();
        var routing = new RoutingDecision(caseId, "code-review", now,
            "reviewer-bot-1", "trust-weighted", 0.87,
            List.of("reviewer-bot-1", "reviewer-bot-2", "reviewer-bot-3"), "highest trust score");
        var cbr = new CbrRetrieval(caseId, "code-review", now,
            3, 0.91, "APPROVED", "security");
        var trust = new TrustAssessment(caseId, "code-review", now,
            "reviewer-bot-1", 0.89, 0.70, true);

        when(service.getSignals(caseId)).thenReturn(List.of(routing, cbr, trust));
        when(service.getSummary(caseId)).thenReturn("Selected reviewer-bot-1 for code-review (score: 0.87)");

        var response = resource.getExplanation(caseId);

        assertThat(response.caseId()).isEqualTo(caseId);
        assertThat(response.textSummary()).contains("reviewer-bot-1");

        assertThat(response.selected()).isNotNull();
        assertThat(response.selected().actorId()).isEqualTo("reviewer-bot-1");
        assertThat(response.selected().score()).isEqualTo(0.87);
        assertThat(response.selected().strategyId()).isEqualTo("trust-weighted");

        assertThat(response.alternatives()).hasSize(2);
        assertThat(response.alternatives().stream().map(RoutingExplanationResource.AlternativeReviewer::actorId))
            .containsExactlyInAnyOrder("reviewer-bot-2", "reviewer-bot-3");

        assertThat(response.signals()).hasSize(3);
        assertThat(response.signals().get(0).type()).isEqualTo("RoutingDecision");
        assertThat(response.signals().get(1).type()).isEqualTo("CbrRetrieval");
        assertThat(response.signals().get(1).summary()).contains("3 similar cases");
        assertThat(response.signals().get(2).type()).isEqualTo("TrustAssessment");
        assertThat(response.signals().get(2).summary()).contains("0.89");
    }

    @Test
    void getExplanation_handlesNoSignals() {
        var service = mock(RoutingExplanationService.class);
        var resource = new RoutingExplanationResource();
        resource.explanationService = service;

        when(service.getSignals("empty-case")).thenReturn(List.of());
        when(service.getSummary("empty-case")).thenReturn("");

        var response = resource.getExplanation("empty-case");

        assertThat(response.caseId()).isEqualTo("empty-case");
        assertThat(response.selected()).isNull();
        assertThat(response.alternatives()).isEmpty();
        assertThat(response.signals()).isEmpty();
        assertThat(response.textSummary()).isEmpty();
    }

    @Test
    void getExplanation_handlesNoRoutingDecision() {
        var service = mock(RoutingExplanationService.class);
        var resource = new RoutingExplanationResource();
        resource.explanationService = service;

        var caseId = "case-456";
        var trust = new TrustAssessment(caseId, "code-review", Instant.now(),
            "reviewer-bot-1", 0.75, 0.70, true);
        when(service.getSignals(caseId)).thenReturn(List.of(trust));
        when(service.getSummary(caseId)).thenReturn("Trust assessment for reviewer-bot-1: 0.75 (passed)");

        var response = resource.getExplanation(caseId);

        assertThat(response.selected()).isNull();
        assertThat(response.alternatives()).isEmpty();
        assertThat(response.signals()).hasSize(1);
    }
}
