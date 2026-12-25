package io.casehub.devtown.review.cbr;

import io.casehub.neocortex.memory.cbr.CbrOutcome;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OutcomeMapperTest {

    @Test
    void approvedMapsToFullSuccess() {
        var outcome = OutcomeMapper.fromCapabilityResult("APPROVED", "security-review");
        assertThat(outcome.result()).isEqualTo(CbrOutcome.Outcome.SUCCESS);
        assertThat(outcome.successRate()).isEqualTo(1.0);
    }

    @Test
    void passedMapsToFullSuccess() {
        var outcome = OutcomeMapper.fromCapabilityResult("PASSED", "ci-runner");
        assertThat(outcome.result()).isEqualTo(CbrOutcome.Outcome.SUCCESS);
    }

    @Test
    void rejectedMapsToFailure() {
        var outcome = OutcomeMapper.fromCapabilityResult("REJECTED", "security-review");
        assertThat(outcome.result()).isEqualTo(CbrOutcome.Outcome.FAILURE);
        assertThat(outcome.successRate()).isEqualTo(0.0);
    }

    @Test
    void completedWithFindingsMapsToPartial() {
        var outcome = OutcomeMapper.fromCapabilityResult("COMPLETED_WITH_FINDINGS", "style-check");
        assertThat(outcome.result()).isEqualTo(CbrOutcome.Outcome.PARTIAL);
        assertThat(outcome.successRate()).isEqualTo(0.5);
    }

    @Test
    void unknownOutcomeMapsToFailure() {
        var outcome = OutcomeMapper.fromCapabilityResult("UNKNOWN", "test");
        assertThat(outcome.result()).isEqualTo(CbrOutcome.Outcome.FAILURE);
    }

    @Test
    void detailIncludesCapabilityAndOutcome() {
        var outcome = OutcomeMapper.fromCapabilityResult("APPROVED", "security-review");
        assertThat(outcome.detail()).isEqualTo("security-review:APPROVED");
    }
}
