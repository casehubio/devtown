package io.casehub.devtown.review;

import io.casehub.agency.core.invoke.StructuredAgentInvoker;
import io.casehub.agency.core.invoke.StructuredAgentInvoker.InvocationResult;
import io.casehub.eidos.api.AgentCapability;
import io.casehub.eidos.api.AgentRegistry;
import dev.langchain4j.model.chat.ChatModel;
import org.jboss.logging.Logger;

public abstract class LlmAgentBase {

    private static final Logger log = Logger.getLogger(LlmAgentBase.class);

    protected static final int MAX_RETRIES = 2;

    protected abstract ChatModel chatModel();

    protected abstract AgentRegistry agentRegistry();

    protected abstract String agentId();

    protected abstract String systemPromptBody();

    public abstract String capability();

    protected String resolveModelRef() {
        AgentRegistry registry = agentRegistry();
        if (registry == null) {
            return null;
        }
        return registry.findById(agentId(), "default")
                       .flatMap(desc -> desc.capabilities().stream()
                                            .filter(c -> c.name().equals(capability()))
                                            .findFirst()
                                            .map(AgentCapability::modelRef))
                       .orElse(null);
    }

    protected String resolveSystemPrompt() {
        AgentRegistry registry = agentRegistry();
        if (registry == null) {
            return null;
        }
        return registry.findById(agentId(), "default")
                       .map(desc -> {
                           java.util.Map<String, Object> ext = desc.extensionData();
                           if (ext == null) {return null;}
                           Object raw = ext.get("systemPrompt");
                           if (raw == null) {return null;}
                           if (!(raw instanceof String s)) {
                               throw new IllegalStateException(
                                       "extensionData.systemPrompt must be a String, was: "
                                       + raw.getClass().getSimpleName());
                           }
                           return s;
                       })
                       .orElse(null);
    }

    protected <T> InvocationResult<T> invokeWithRetry(
            String systemPrompt, String userPrompt, int maxRetries, Class<T> responseType) {
        InvocationResult<T> result = null;
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            result = StructuredAgentInvoker.invoke(chatModel(), systemPrompt, userPrompt, responseType);
            if (!(result instanceof InvocationResult.AgentError<T>)) {
                return result;
            }
            if (attempt < maxRetries) {
                log.debugf("Retry %d/%d for %s: %s", attempt + 1, maxRetries,
                           agentId(), ((InvocationResult.AgentError<T>) result).reason());
            }
        }
        return result;
    }
}
