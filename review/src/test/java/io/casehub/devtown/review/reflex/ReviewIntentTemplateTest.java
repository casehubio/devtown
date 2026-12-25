package io.casehub.devtown.review.reflex;

import io.casehub.template.registry.InMemoryTemplateRegistry;
import io.casehub.template.registry.TemplateMatch;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewIntentTemplateTest {

    private InMemoryTemplateRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new InMemoryTemplateRegistry();
        registry.register(ReviewIntentRegistrar.buildNamespace());
    }

    @Test
    void resolvesLgtmToApproval() {
        var result = registry.match(ReviewIntentNamespace.NAMESPACE, "LGTM");
        assertThat(result).isInstanceOf(TemplateMatch.Matched.class);
        assertThat(((TemplateMatch.Matched) result).templateName()).isEqualTo("approve-pr");
    }

    @Test
    void resolvesApproveToApproval() {
        var result = registry.match(ReviewIntentNamespace.NAMESPACE, "approve");
        assertThat(result).isInstanceOf(TemplateMatch.Matched.class);
        assertThat(((TemplateMatch.Matched) result).templateName()).isEqualTo("approve-pr");
    }

    @Test
    void resolvesRequestChanges() {
        var result = registry.match(ReviewIntentNamespace.NAMESPACE, "needs work");
        assertThat(result).isInstanceOf(TemplateMatch.Matched.class);
        assertThat(((TemplateMatch.Matched) result).templateName()).isEqualTo("request-changes");
    }

    @Test
    void unresolvedForUnknownText() {
        var result = registry.match(ReviewIntentNamespace.NAMESPACE, "I noticed the formatting is inconsistent on line 42");
        assertThat(result).isNotInstanceOf(TemplateMatch.Matched.class);
    }

    @Test
    void resolvesEscalateToSecurity() {
        var result = registry.match(ReviewIntentNamespace.NAMESPACE, "needs security review");
        assertThat(result).isInstanceOf(TemplateMatch.Matched.class);
        assertThat(((TemplateMatch.Matched) result).templateName()).isEqualTo("escalate-security");
    }

    @Test
    void resolvesHoldPr() {
        var result = registry.match(ReviewIntentNamespace.NAMESPACE, "hold");
        assertThat(result).isInstanceOf(TemplateMatch.Matched.class);
        assertThat(((TemplateMatch.Matched) result).templateName()).isEqualTo("hold-pr");
    }

    @Test
    void resolvesAddToMergeQueue() {
        var result = registry.match(ReviewIntentNamespace.NAMESPACE, "add to merge queue");
        assertThat(result).isInstanceOf(TemplateMatch.Matched.class);
        assertThat(((TemplateMatch.Matched) result).templateName()).isEqualTo("add-to-merge-queue");
    }

    @Test
    void resolvesEscalateArchitecture() {
        var result = registry.match(ReviewIntentNamespace.NAMESPACE, "needs architecture review");
        assertThat(result).isInstanceOf(TemplateMatch.Matched.class);
        assertThat(((TemplateMatch.Matched) result).templateName()).isEqualTo("escalate-architecture");
    }
}
