package io.casehub.devtown.review.narrative;

import io.casehub.agency.perception.narrative.CbrRetrieval;
import io.casehub.agency.perception.narrative.DecisionSignal;
import io.casehub.agency.perception.narrative.RoutingDecision;
import io.casehub.agency.perception.narrative.TrustAssessment;
import io.casehub.agency.summarisation.EventStreamBus;

import java.time.Instant;
import java.util.List;

@jakarta.enterprise.context.ApplicationScoped
public class ReviewSignalEmitter {

    private final EventStreamBus<DecisionSignal> signalBus;

    @jakarta.inject.Inject
    public ReviewSignalEmitter(EventStreamBus<DecisionSignal> signalBus) {
        this.signalBus = signalBus;
    }

    public void emitRouting(String caseId, String stepName,
                            String selectedAgentId, List<String> candidateIds,
                            double score, String reason) {
        signalBus.publish(wrap(new RoutingDecision(
                caseId, stepName, Instant.now(),
                selectedAgentId, "trust-weighted", score, candidateIds, reason)));
    }

    public void emitCbrRetrieval(String caseId, String stepName,
                                 int retrievedCount, double topSimilarity,
                                 String topCaseOutcome, String domain) {
        signalBus.publish(wrap(new CbrRetrieval(
                caseId, stepName, Instant.now(),
                retrievedCount, topSimilarity, topCaseOutcome, domain)));
    }

    public void emitTrustAssessment(String caseId, String stepName,
                                    String agentId, double trustScore,
                                    double threshold, boolean passed) {
        signalBus.publish(wrap(new TrustAssessment(
                caseId, stepName, Instant.now(),
                agentId, trustScore, threshold, passed)));
    }

    private static io.casehub.agency.summarisation.LevelEvent<DecisionSignal> wrap(DecisionSignal signal) {
        return new io.casehub.agency.summarisation.LevelEvent<>(signal, System.currentTimeMillis(),
                                                                new io.casehub.agency.summarisation.EventLevel("decision-signals", 0), null);
    }
}
