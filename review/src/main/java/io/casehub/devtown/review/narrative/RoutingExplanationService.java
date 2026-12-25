package io.casehub.devtown.review.narrative;

import io.casehub.agency.perception.narrative.DecisionSignal;
import io.casehub.agency.perception.narrative.RoutingDecision;
import io.casehub.agency.perception.narrative.CbrRetrieval;
import io.casehub.agency.perception.narrative.TrustAssessment;
import io.casehub.agency.summarisation.EventStreamBus;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@jakarta.enterprise.context.ApplicationScoped
public class RoutingExplanationService {

    private final Map<String, List<DecisionSignal>> signalsByCase = new ConcurrentHashMap<>();

    @jakarta.inject.Inject
    public RoutingExplanationService(EventStreamBus<DecisionSignal> signalBus) {
        signalBus.subscribe(e -> true, event -> {
            signalsByCase.computeIfAbsent(event.payload().caseId(), k -> new CopyOnWriteArrayList<>())
                .add(event.payload());
        });
    }

    public List<DecisionSignal> getSignals(String caseId) {
        return List.copyOf(signalsByCase.getOrDefault(caseId, List.of()));
    }

    public String getSummary(String caseId) {
        var signals = signalsByCase.getOrDefault(caseId, List.of());
        if (signals.isEmpty()) return "";

        var sb = new StringBuilder();
        for (var signal : signals) {
            switch (signal) {
                case RoutingDecision r -> sb.append("Selected ").append(r.selectedAgentId())
                    .append(" for ").append(r.stepName())
                    .append(" (score: ").append(String.format("%.2f", r.score()))
                    .append(r.reason() != null ? ", reason: " + r.reason() : "")
                    .append(")\n");
                case CbrRetrieval c -> sb.append("CBR retrieved ").append(c.retrievedCount())
                    .append(" similar cases for ").append(c.stepName())
                    .append(" (top similarity: ").append(String.format("%.2f", c.topSimilarity()))
                    .append(")\n");
                case TrustAssessment t -> sb.append("Trust assessment for ").append(t.agentId())
                    .append(": ").append(String.format("%.2f", t.trustScore()))
                    .append(t.passed() ? " (passed)" : " (failed)")
                    .append("\n");
                default -> {}
            }
        }
        return sb.toString().strip();
    }

    public void evict(String caseId) {
        signalsByCase.remove(caseId);
    }
}
