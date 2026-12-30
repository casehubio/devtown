package io.casehub.devtown.app;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.casehub.platform.agent.AgentEvent;
import io.casehub.platform.agent.AgentSessionConfig;
import io.casehub.platform.agent.router.ChatModelBackend;
import io.casehub.platform.agent.simulation.SimulatedAgentBackend;
import io.casehub.platform.simulation.SimulationRuntime;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

@ApplicationScoped
class TestSimulationChatModelBackend implements ChatModelBackend {

    @Inject Instance<SimulationRuntime> simulationRuntime;

    @Override
    public String key() {
        return "simulation";
    }

    @Override
    public ChatModel chatModel() {
        return new ChatModel() {
            @Override
            public ChatResponse doChat(ChatRequest request) {
                return TestSimulationChatModelBackend.this.doChat(request);
            }
        };
    }

    private ChatResponse doChat(ChatRequest request) {
        if (simulationRuntime.isResolvable()) {
            var backend = new SimulatedAgentBackend(simulationRuntime.get());
            String systemPrompt = "";
            String userPrompt = "";
            for (ChatMessage msg : request.messages()) {
                if (msg instanceof SystemMessage sm) {
                    systemPrompt = sm.text();
                } else if (msg instanceof UserMessage um) {
                    userPrompt = um.singleText();
                }
            }

            var config = AgentSessionConfig.of(systemPrompt, userPrompt);
            var text = new StringBuilder();
            backend.invoke(config)
                    .subscribe().asStream()
                    .forEach(event -> {
                        if (event instanceof AgentEvent.TextDelta td) {
                            text.append(td.text());
                        }
                    });

            if (!text.isEmpty()) {
                return ChatResponse.builder()
                        .aiMessage(AiMessage.from(text.toString()))
                        .build();
            }
        }

        return ChatResponse.builder()
                .aiMessage(AiMessage.from("{}"))
                .build();
    }
}
