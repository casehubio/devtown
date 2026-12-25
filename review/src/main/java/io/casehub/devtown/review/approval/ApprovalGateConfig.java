package io.casehub.devtown.review.approval;

import io.casehub.agency.deliberation.judgment.protocol.JudgmentAgreementPolicy;
import io.casehub.agency.deliberation.judgment.protocol.MajorityJudgmentAgreement;
import io.casehub.agency.deliberation.judgment.protocol.ThresholdJudgmentAgreement;
import io.casehub.agency.deliberation.judgment.protocol.UnanimousJudgmentAgreement;

public final class ApprovalGateConfig {

    public enum RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }

    public static JudgmentAgreementPolicy policyForRisk(RiskLevel level) {
        return switch (level) {
            case LOW, MEDIUM -> new ThresholdJudgmentAgreement(1);
            case HIGH -> new MajorityJudgmentAgreement();
            case CRITICAL -> new UnanimousJudgmentAgreement();
        };
    }

    public static int reviewerCountForRisk(RiskLevel level) {
        return switch (level) {
            case LOW -> 1;
            case MEDIUM -> 2;
            case HIGH -> 3;
            case CRITICAL -> 3;
        };
    }

    private ApprovalGateConfig() {}
}
