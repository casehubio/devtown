package io.casehub.devtown.app.api.dto;

import java.util.List;

public record NarrativeState(
        List<StepDecisionSummary> steps,
        DecisionNarrative narrative
) {
    public static NarrativeState empty() {
        return new NarrativeState(List.of(), new DecisionNarrative("", List.of(), 0.0));
    }

    public record StepDecisionSummary(
            String caseId,
            String stepName,
            List<SignalDigest> signals
    ) {}

    public record SignalDigest(
            String type,
            String summary,
            List<String> keyFacts,
            double confidence
    ) {}

    public record DecisionNarrative(
            String explanation,
            List<String> evidenceSources,
            double confidence
    ) {}
}
