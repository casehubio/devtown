package io.casehub.devtown.app.api;

import io.casehub.agency.perception.narrative.CbrRetrieval;
import io.casehub.agency.perception.narrative.DecisionSignal;
import io.casehub.agency.perception.narrative.DeliberationOutcome;
import io.casehub.agency.perception.narrative.ModelSelection;
import io.casehub.agency.perception.narrative.RoutingDecision;
import io.casehub.agency.perception.narrative.StepOutcome;
import io.casehub.agency.perception.narrative.TrustAssessment;
import io.casehub.devtown.app.api.dto.NarrativeState;
import io.casehub.devtown.app.api.dto.NarrativeState.DecisionNarrative;
import io.casehub.devtown.app.api.dto.NarrativeState.SignalDigest;
import io.casehub.devtown.app.api.dto.NarrativeState.StepDecisionSummary;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

@ApplicationScoped
public class NarrativeAdapterService {

    public NarrativeState adapt(String caseId, List<DecisionSignal> signals, String textSummary) {
        List<StepDecisionSummary> steps = signals.isEmpty()
                ? List.of()
                : signals.stream()
                        .collect(Collectors.groupingBy(DecisionSignal::stepName, LinkedHashMap::new, Collectors.toList()))
                        .entrySet().stream()
                        .map(e -> new StepDecisionSummary(caseId, e.getKey(),
                                e.getValue().stream().map(this::toDigest).toList()))
                        .toList();

        double avgConfidence = steps.stream()
                .flatMap(s -> s.signals().stream())
                .mapToDouble(SignalDigest::confidence)
                .average()
                .orElse(0.0);

        var narrative = new DecisionNarrative(
                textSummary != null ? textSummary : "",
                List.of(),
                avgConfidence
        );

        return new NarrativeState(steps, narrative);
    }

    private SignalDigest toDigest(DecisionSignal signal) {
        return switch (signal) {
            case RoutingDecision r -> new SignalDigest(
                    "ROUTING",
                    "Selected %s via %s (score: %.2f)".formatted(r.selectedAgentId(), r.strategyId(), r.score()),
                    List.of(
                            "Selected: " + r.selectedAgentId(),
                            "Strategy: " + r.strategyId(),
                            "Reason: " + (r.reason() != null ? r.reason() : "none"),
                            "Candidates: " + r.candidateIds().size()
                    ),
                    r.score()
            );
            case CbrRetrieval c -> new SignalDigest(
                    "CBR",
                    "%d similar cases found, best match %.2f".formatted(c.retrievedCount(), c.topSimilarity()),
                    List.of(
                            "Retrieved: " + c.retrievedCount(),
                            "Top similarity: " + String.format("%.2f", c.topSimilarity())
                    ),
                    c.topSimilarity()
            );
            case TrustAssessment t -> new SignalDigest(
                    "TRUST",
                    "%s trust: %.2f (threshold %.2f, %s)".formatted(
                            t.agentId(), t.trustScore(), t.threshold(), t.passed() ? "passed" : "failed"),
                    List.of(
                            "Agent: " + t.agentId(),
                            "Score: " + String.format("%.2f", t.trustScore()),
                            "Threshold: " + String.format("%.2f", t.threshold()),
                            "Result: " + (t.passed() ? "passed" : "failed")
                    ),
                    t.trustScore()
            );
            case DeliberationOutcome d -> new SignalDigest(
                    "DELIBERATION",
                    "Deliberation: %s after %d rounds".formatted(d.outcome(), d.rounds()),
                    List.of(
                            "Outcome: " + d.outcome(),
                            "Rounds: " + d.rounds()
                    ),
                    d.rounds() > 0 ? 1.0 / d.rounds() : 0.0
            );
            case StepOutcome s -> new SignalDigest(
                    "STEP_OUTCOME",
                    "Step %s: %s".formatted(s.stepName(), s.status()),
                    List.of(
                            "Step: " + s.stepName(),
                            "Status: " + s.status()
                    ),
                    "COMPLETED".equals(s.status()) ? 1.0 : 0.0
            );
            case ModelSelection m -> new SignalDigest(
                    "MODEL_SELECTION",
                    "Model: %s (%s)".formatted(m.displayName(), m.modelTier()),
                    List.of(
                            "Model: " + m.displayName(),
                            "Tier: " + m.modelTier()
                    ),
                    1.0
            );
        };
    }
}
