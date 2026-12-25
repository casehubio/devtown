package io.casehub.devtown.review.reflex;

import io.casehub.template.registry.TemplateMatch;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class ReviewReflexService {

    private final UnifiedTemplateRegistry registry;

    @Inject
    public ReviewReflexService(UnifiedTemplateRegistry registry) {
        this.registry = registry;
    }

    public Optional<Map<String, Object>> tryDispatch(String text, String principalId) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        var match = registry.match(ReviewIntentNamespace.NAMESPACE, text);
        if (match instanceof TemplateMatch.Matched matched) {
            return ReflexContextMapping.contextWriteFor(matched.templateName());
        }
        return Optional.empty();
    }
}
