package io.casehub.devtown.review.approval;

import io.casehub.agency.deliberation.judgment.protocol.MajorityJudgmentAgreement;
import io.casehub.agency.deliberation.judgment.protocol.ThresholdJudgmentAgreement;
import io.casehub.agency.deliberation.judgment.protocol.UnanimousJudgmentAgreement;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApprovalGateConfigTest {

    @Test
    void lowRiskUsesThresholdOne() {
        var policy = ApprovalGateConfig.policyForRisk(ApprovalGateConfig.RiskLevel.LOW);
        assertThat(policy).isInstanceOf(ThresholdJudgmentAgreement.class);
    }

    @Test
    void mediumRiskUsesThresholdOne() {
        var policy = ApprovalGateConfig.policyForRisk(ApprovalGateConfig.RiskLevel.MEDIUM);
        assertThat(policy).isInstanceOf(ThresholdJudgmentAgreement.class);
    }

    @Test
    void highRiskUsesMajority() {
        var policy = ApprovalGateConfig.policyForRisk(ApprovalGateConfig.RiskLevel.HIGH);
        assertThat(policy).isInstanceOf(MajorityJudgmentAgreement.class);
    }

    @Test
    void criticalRiskUsesUnanimous() {
        var policy = ApprovalGateConfig.policyForRisk(ApprovalGateConfig.RiskLevel.CRITICAL);
        assertThat(policy).isInstanceOf(UnanimousJudgmentAgreement.class);
    }

    @Test
    void lowRiskHasOneReviewer() {
        assertThat(ApprovalGateConfig.reviewerCountForRisk(ApprovalGateConfig.RiskLevel.LOW)).isEqualTo(1);
    }

    @Test
    void highRiskHasThreeReviewers() {
        assertThat(ApprovalGateConfig.reviewerCountForRisk(ApprovalGateConfig.RiskLevel.HIGH)).isEqualTo(3);
    }

    @Test
    void thresholdOnePolicyApprovesWithSingleReviewer() {
        var policy = ApprovalGateConfig.policyForRisk(ApprovalGateConfig.RiskLevel.LOW);
        assertThat(policy).isInstanceOf(ThresholdJudgmentAgreement.class);
        assertThat(((ThresholdJudgmentAgreement) policy).minApprovals()).isEqualTo(1);
    }
}
