package io.casehub.devtown.review.reflex;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ReflexContextMappingTest {

    @Test
    void approveMapsToHumanApprovalApproved() {
        var result = ReflexContextMapping.contextWriteFor("approve-pr");
        assertThat(result).isPresent();
        assertThat(result.get()).containsEntry("humanApproval", Map.of("outcome", "APPROVED"));
    }

    @Test
    void requestChangesMapsToRejected() {
        var result = ReflexContextMapping.contextWriteFor("request-changes");
        assertThat(result).isPresent();
        assertThat(result.get()).containsEntry("humanApproval", Map.of("outcome", "REJECTED"));
    }

    @Test
    void escalateSecurityMapsToActivationSource() {
        var result = ReflexContextMapping.contextWriteFor("escalate-security");
        assertThat(result).isPresent();
        assertThat(result.get()).containsKey("securityReview");
    }

    @Test
    void unknownIntentReturnsEmpty() {
        var result = ReflexContextMapping.contextWriteFor("unknown-intent");
        assertThat(result).isEmpty();
    }

    @Test
    void holdMapsToActiveHold() {
        var result = ReflexContextMapping.contextWriteFor("hold-pr");
        assertThat(result).isPresent();
        assertThat(result.get()).containsKey("hold");
    }

    @Test
    void addToMergeQueueMapsToPolicyEnabled() {
        var result = ReflexContextMapping.contextWriteFor("add-to-merge-queue");
        assertThat(result).isPresent();
        assertThat(result.get()).containsKey("policy");
    }
}
