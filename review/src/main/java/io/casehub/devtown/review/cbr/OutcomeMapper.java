package io.casehub.devtown.review.cbr;

import io.casehub.neocortex.memory.cbr.CbrOutcome;

import java.time.Instant;

public final class OutcomeMapper {

    public static CbrOutcome fromCapabilityResult(String outcome, String capabilityName) {
        double rate = switch (outcome) {
            case "APPROVED", "PASSED" -> 1.0;
            case "COMPLETED_WITH_FINDINGS" -> 0.5;
            default -> 0.0;
        };
        return CbrOutcome.of(rate, capabilityName + ":" + outcome, Instant.now());
    }

    private OutcomeMapper() {}
}
