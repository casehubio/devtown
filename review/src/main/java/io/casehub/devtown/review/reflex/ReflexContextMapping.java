package io.casehub.devtown.review.reflex;

import java.util.Map;
import java.util.Optional;

public final class ReflexContextMapping {

    private static final Map<String, Map<String, Object>> MAPPINGS = Map.of(
        "approve-pr", Map.of("humanApproval", Map.of("outcome", "APPROVED")),
        "request-changes", Map.of("humanApproval", Map.of("outcome", "REJECTED")),
        "escalate-security", Map.of("securityReview", Map.of("activationSource", "manual-escalation")),
        "escalate-architecture", Map.of("architectureReview", Map.of("activationSource", "manual-escalation")),
        "add-to-merge-queue", Map.of("policy", Map.of("mergeQueueEnabled", true)),
        "hold-pr", Map.of("hold", Map.of("active", true, "reason", "manual hold"))
    );

    public static Optional<Map<String, Object>> contextWriteFor(String intentName) {
        return Optional.ofNullable(MAPPINGS.get(intentName));
    }

    private ReflexContextMapping() {}
}
