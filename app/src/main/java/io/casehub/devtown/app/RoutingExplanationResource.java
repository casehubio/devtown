package io.casehub.devtown.app;

import io.casehub.agency.perception.narrative.CbrRetrieval;
import io.casehub.agency.perception.narrative.DecisionSignal;
import io.casehub.agency.perception.narrative.DeliberationOutcome;
import io.casehub.agency.perception.narrative.ModelSelection;
import io.casehub.agency.perception.narrative.RoutingDecision;
import io.casehub.agency.perception.narrative.StepOutcome;
import io.casehub.agency.perception.narrative.TrustAssessment;
import io.casehub.devtown.review.narrative.RoutingExplanationService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

@Path("/api/v1/reviews/{caseId}/routing-explanation")
@Produces(MediaType.APPLICATION_JSON)
@io.casehub.platform.api.mcp.HandWrittenEndpoint("read-only query endpoint for routing explanation signals")
public class RoutingExplanationResource {

    @Inject
    RoutingExplanationService explanationService;

    public record RoutingExplanationResponse(
        String caseId,
        SelectedReviewer selected,
        List<AlternativeReviewer> alternatives,
        List<SignalEntry> signals,
        String textSummary
    ) {}

    public record SelectedReviewer(String actorId, double score, String strategyId, String reason) {}
    public record AlternativeReviewer(String actorId) {}
    public record SignalEntry(String type, String summary) {}

    @GET
    public RoutingExplanationResponse getExplanation(@PathParam("caseId") String caseId) {
        var signals = explanationService.getSignals(caseId);
        var textSummary = explanationService.getSummary(caseId);

        SelectedReviewer selected = null;
        List<AlternativeReviewer> alternatives = List.of();

        var lastRouting = signals.stream()
            .filter(RoutingDecision.class::isInstance)
            .map(RoutingDecision.class::cast)
            .reduce((first, second) -> second);

        if (lastRouting.isPresent()) {
            var r = lastRouting.get();
            selected = new SelectedReviewer(r.selectedAgentId(), r.score(), r.strategyId(), r.reason());
            alternatives = r.candidateIds().stream()
                .filter(id -> !id.equals(r.selectedAgentId()))
                .map(AlternativeReviewer::new)
                .toList();
        }

        var signalEntries = signals.stream()
            .map(RoutingExplanationResource::toSignalEntry)
            .toList();

        return new RoutingExplanationResponse(caseId, selected, alternatives, signalEntries, textSummary);
    }

    private static SignalEntry toSignalEntry(DecisionSignal signal) {
        return switch (signal) {
            case RoutingDecision r -> new SignalEntry("RoutingDecision",
                "Selected %s via %s (score: %.2f)".formatted(r.selectedAgentId(), r.strategyId(), r.score()));
            case CbrRetrieval c -> new SignalEntry("CbrRetrieval",
                "%d similar cases found, best match %.2f".formatted(c.retrievedCount(), c.topSimilarity()));
            case TrustAssessment t -> new SignalEntry("TrustAssessment",
                "%s trust: %.2f (threshold %.2f, %s)".formatted(
                    t.agentId(), t.trustScore(), t.threshold(), t.passed() ? "passed" : "failed"));
            case DeliberationOutcome d -> new SignalEntry("DeliberationOutcome",
                "Deliberation: %s after %d rounds".formatted(d.outcome(), d.rounds()));
            case StepOutcome s -> new SignalEntry("StepOutcome",
                "Step %s: %s".formatted(s.stepName(), s.status()));
            case ModelSelection m -> new SignalEntry("ModelSelection",
                "Model: %s (%s)".formatted(m.displayName(), m.modelTier()));
        };
    }
}
