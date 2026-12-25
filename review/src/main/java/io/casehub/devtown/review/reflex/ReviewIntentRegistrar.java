package io.casehub.devtown.review.reflex;

import io.casehub.template.registry.TemplateDefinition;
import io.casehub.template.registry.TemplateNamespace;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

import java.util.LinkedHashMap;
import java.util.Map;

@ApplicationScoped
public class ReviewIntentRegistrar {

    private final UnifiedTemplateRegistry registry;

    @Inject
    public ReviewIntentRegistrar(UnifiedTemplateRegistry registry) {
        this.registry = registry;
    }

    void onStartup(@Observes io.quarkus.runtime.StartupEvent event) {
        registry.register(buildNamespace());
    }

    public static TemplateNamespace buildNamespace() {
        Map<String, TemplateDefinition> templates = new LinkedHashMap<>();

        templates.put("approve-pr", TemplateDefinition.builder("approve-pr")
                .pattern("approve").pattern("LGTM").pattern("looks good")
                .pattern("ship it").pattern("approved").pattern("+1")
                .build());

        templates.put("request-changes", TemplateDefinition.builder("request-changes")
                .pattern("request changes").pattern("needs work")
                .pattern("please fix").pattern("not ready").pattern("changes requested")
                .build());

        templates.put("escalate-security", TemplateDefinition.builder("escalate-security")
                .pattern("needs security review").pattern("flag for security")
                .pattern("security concern").pattern("security issue")
                .build());

        templates.put("escalate-architecture", TemplateDefinition.builder("escalate-architecture")
                .pattern("needs architecture review").pattern("flag for arch review")
                .pattern("architecture concern")
                .build());

        templates.put("add-to-merge-queue", TemplateDefinition.builder("add-to-merge-queue")
                .pattern("add to merge queue").pattern("queue for merge")
                .pattern("merge when ready").pattern("enqueue")
                .build());

        templates.put("hold-pr", TemplateDefinition.builder("hold-pr")
                .pattern("hold").pattern("don't merge").pattern("pause")
                .pattern("wait").pattern("hold off")
                .build());

        return new TemplateNamespace(ReviewIntentNamespace.NAMESPACE, templates);
    }
}
