package io.casehub.devtown.app.api;

import io.casehub.agency.perception.narrative.CbrRetrieval;
import io.casehub.agency.perception.narrative.DecisionSignal;
import io.casehub.agency.perception.narrative.DeliberationOutcome;
import io.casehub.agency.perception.narrative.RoutingDecision;
import io.casehub.agency.perception.narrative.StepOutcome;
import io.casehub.agency.perception.narrative.TrustAssessment;
import io.casehub.devtown.app.api.dto.NarrativeState;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NarrativeAdapterServiceTest {

    private final NarrativeAdapterService adapter = new NarrativeAdapterService();
    private static final Instant NOW = Instant.now();

    @Test
    void emptySignalListProducesEmptySteps() {
        var result = adapter.adapt("case-1", List.of(), "");
        assertTrue(result.steps().isEmpty());
    }

    @Test
    void emptyTextSummaryProducesEmptyExplanation() {
        var result = adapter.adapt("case-1", List.of(), "");
        assertEquals("", result.narrative().explanation());
    }

    @Test
    void nullTextSummaryProducesEmptyExplanation() {
        var result = adapter.adapt("case-1", List.of(), null);
        assertEquals("", result.narrative().explanation());
    }

    @Test
    void textSummaryMapsToNarrativeExplanation() {
        var result = adapter.adapt("case-1", List.of(routing()), "Reviewer selected based on trust score");
        assertEquals("Reviewer selected based on trust score", result.narrative().explanation());
    }

    @Test
    void routingDecisionMapsToSignalDigest() {
        var signal = routing();
        var result = adapter.adapt("case-1", List.of(signal), "");
        assertEquals(1, result.steps().size());
        var digest = result.steps().getFirst().signals().getFirst();
        assertEquals("ROUTING", digest.type());
        assertTrue(digest.summary().contains("reviewer-bot-1"));
        assertTrue(digest.keyFacts().stream().anyMatch(f -> f.contains("reviewer-bot-1")));
        assertEquals(0.85, digest.confidence(), 0.001);
    }

    @Test
    void cbrRetrievalMapsToSignalDigest() {
        var signal = new CbrRetrieval("case-1", "review", NOW, 5, 0.92, "approved", "default");
        var result = adapter.adapt("case-1", List.of(signal), "");
        var digest = result.steps().getFirst().signals().getFirst();
        assertEquals("CBR", digest.type());
        assertTrue(digest.keyFacts().stream().anyMatch(f -> f.contains("5")));
        assertEquals(0.92, digest.confidence(), 0.001);
    }

    @Test
    void trustAssessmentMapsToSignalDigest() {
        var signal = new TrustAssessment("case-1", "review", NOW, "reviewer-bot-1", 0.75, 0.5, true);
        var result = adapter.adapt("case-1", List.of(signal), "");
        var digest = result.steps().getFirst().signals().getFirst();
        assertEquals("TRUST", digest.type());
        assertTrue(digest.keyFacts().stream().anyMatch(f -> f.contains("passed")));
        assertEquals(0.75, digest.confidence(), 0.001);
    }

    @Test
    void trustAssessmentFailedReflectsInDigest() {
        var signal = new TrustAssessment("case-1", "review", NOW, "reviewer-bot-2", 0.3, 0.5, false);
        var result = adapter.adapt("case-1", List.of(signal), "");
        var digest = result.steps().getFirst().signals().getFirst();
        assertTrue(digest.keyFacts().stream().anyMatch(f -> f.contains("failed")));
    }

    @Test
    void deliberationOutcomeMapsToSignalDigest() {
        var signal = new DeliberationOutcome("case-1", "review", NOW, "CONSENSUS", 3, null, List.of());
        var result = adapter.adapt("case-1", List.of(signal), "");
        var digest = result.steps().getFirst().signals().getFirst();
        assertEquals("DELIBERATION", digest.type());
        assertTrue(digest.summary().contains("3 rounds"));
    }

    @Test
    void stepOutcomeMapsToSignalDigest() {
        var signal = new StepOutcome("case-1", "assign-reviewer", NOW, "COMPLETED", null, null, Duration.ofSeconds(5));
        var result = adapter.adapt("case-1", List.of(signal), "");
        var step = result.steps().stream()
                .filter(s -> s.stepName().equals("assign-reviewer"))
                .findFirst().orElseThrow();
        var digest = step.signals().getFirst();
        assertEquals("STEP_OUTCOME", digest.type());
        assertTrue(digest.keyFacts().stream().anyMatch(f -> f.contains("assign-reviewer")));
        assertEquals(1.0, digest.confidence(), 0.001);
    }

    @Test
    void allFiveSignalTypesProduceCorrectDigests() {
        List<DecisionSignal> signals = List.of(
                routing(),
                new CbrRetrieval("case-1", "review", NOW, 3, 0.8, null, null),
                new TrustAssessment("case-1", "review", NOW, "bot-1", 0.9, 0.5, true),
                new DeliberationOutcome("case-1", "review", NOW, "CONSENSUS", 2, null, List.of()),
                new StepOutcome("case-1", "review", NOW, "COMPLETED", null, null, Duration.ofSeconds(1))
        );
        var result = adapter.adapt("case-1", signals, "summary");
        assertEquals(1, result.steps().size());
        assertEquals(5, result.steps().getFirst().signals().size());
    }

    @Test
    void signalOrderingIsPreserved() {
        List<DecisionSignal> signals = List.of(
                new TrustAssessment("case-1", "review", NOW, "bot-1", 0.9, 0.5, true),
                routing(),
                new CbrRetrieval("case-1", "review", NOW, 1, 0.5, null, null)
        );
        var result = adapter.adapt("case-1", signals, "");
        var digests = result.steps().getFirst().signals();
        assertEquals("TRUST", digests.get(0).type());
        assertEquals("ROUTING", digests.get(1).type());
        assertEquals("CBR", digests.get(2).type());
    }

    @Test
    void cbrWithZeroRetrievedCountProducesValidDigest() {
        var signal = new CbrRetrieval("case-1", "review", NOW, 0, 0.0, null, null);
        var result = adapter.adapt("case-1", List.of(signal), "");
        var digest = result.steps().getFirst().signals().getFirst();
        assertEquals("CBR", digest.type());
        assertEquals(0.0, digest.confidence(), 0.001);
    }

    @Test
    void signalsWithDifferentStepNamesGroupIntoSeparateSteps() {
        List<DecisionSignal> signals = List.of(
                new RoutingDecision("case-1", "assign-reviewer", NOW, "bot-1", "cbr", 0.8, List.of("bot-1"), null),
                new TrustAssessment("case-1", "assign-reviewer", NOW, "bot-1", 0.9, 0.5, true),
                new StepOutcome("case-1", "deliberation", NOW, "COMPLETED", null, null, Duration.ofSeconds(5))
        );
        var result = adapter.adapt("case-1", signals, "");
        assertEquals(2, result.steps().size());
        assertEquals("assign-reviewer", result.steps().get(0).stepName());
        assertEquals(2, result.steps().get(0).signals().size());
        assertEquals("deliberation", result.steps().get(1).stepName());
        assertEquals(1, result.steps().get(1).signals().size());
    }

    @Test
    void routingDecisionWithNullReasonDoesNotProduceNullInOutput() {
        var signal = new RoutingDecision("case-1", "review", NOW, "bot-1", "cbr", 0.7, List.of("bot-1"), null);
        var result = adapter.adapt("case-1", List.of(signal), "");
        var digest = result.steps().getFirst().signals().getFirst();
        assertFalse(digest.keyFacts().stream().anyMatch(f -> f.contains("null")),
                "keyFacts should not contain raw 'null' string");
    }

    private static RoutingDecision routing() {
        return new RoutingDecision("case-1", "review", NOW,
                "reviewer-bot-1", "cbr-trust", 0.85, List.of("reviewer-bot-1", "reviewer-bot-2"), "highest trust");
    }
}
