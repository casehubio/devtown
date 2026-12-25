package io.casehub.devtown.review.reflex;

import io.casehub.template.registry.InMemoryTemplateRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewReflexServiceTest {

    private ReviewReflexService service;

    @BeforeEach
    void setUp() {
        var registry = new InMemoryTemplateRegistry();
        registry.register(ReviewIntentRegistrar.buildNamespace());
        service = new ReviewReflexService(registry);
    }

    @Test
    void dispatchesApproveIntent() {
        var result = service.tryDispatch("LGTM", "reviewer-1");
        assertThat(result).isPresent();
        assertThat(result.get()).containsEntry("humanApproval", Map.of("outcome", "APPROVED"));
    }

    @Test
    void fallthroughForUnrecognised() {
        var result = service.tryDispatch("The formatting on line 42 is wrong", "reviewer-1");
        assertThat(result).isEmpty();
    }

    @Test
    void dispatchesEscalateSecurityFromNaturalLanguage() {
        var result = service.tryDispatch("needs security review", "reviewer-1");
        assertThat(result).isPresent();
        assertThat(result.get()).containsKey("securityReview");
    }

    @Test
    void dispatchesHold() {
        var result = service.tryDispatch("hold", "reviewer-1");
        assertThat(result).isPresent();
        assertThat(result.get()).containsKey("hold");
    }
}
