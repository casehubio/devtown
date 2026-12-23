package io.casehub.devtown.review;

import dev.langchain4j.model.chat.ChatModel;
import io.casehub.eidos.api.AgentRegistry;

public class DescriptorDrivenReviewerAgent extends LlmReviewerAgent {

    private final ChatModel chatModel;
    private final AgentRegistry                        registry;
    private final String                               agentId;
    private final String                               capabilityName;

    public DescriptorDrivenReviewerAgent(
            ChatModel chatModel, AgentRegistry registry,
            String agentId, String capabilityName) {
        this.chatModel      = chatModel;
        this.registry       = registry;
        this.agentId        = agentId;
        this.capabilityName = capabilityName;
    }

    @Override
    protected ChatModel chatModel() {return chatModel;}

    @Override
    protected AgentRegistry agentRegistry() {return registry;}

    @Override
    public String capability() {return capabilityName;}

    @Override
    protected String agentId() {return agentId;}

    @Override
    protected String systemPromptBody() {
        String prompt = resolveSystemPrompt();
        if (prompt == null) {
            throw new IllegalStateException(
                    "No systemPrompt in descriptor extensionData for "
                    + agentId + "/" + capabilityName);
        }
        return prompt;
    }
}
