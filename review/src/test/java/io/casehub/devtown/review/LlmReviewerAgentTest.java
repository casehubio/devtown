package io.casehub.devtown.review;

import io.casehub.devtown.domain.ReviewFinding;
import io.casehub.eidos.api.AgentRegistry;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class LlmReviewerAgentTest {

    @Test
    void producesStructuredFindings() {
        var json = """
                   {"findings": [{"severity": "HIGH", "category": "injection",
                    "filePath": "src/Api.java",
                    "lineRange": {"startLine": 42, "endLine": 45},
                    "message": "SQL injection via string concat",
                    "confidence": 0.92}]}""";

        var agent   = createTestAgent(json);
        var diff    = sampleDiff("src/Api.java", "+ String sql = \"SELECT * FROM users WHERE id=\" + id;");
        var context = new ReviewContext(samplePr(), diff);

        var outcome = agent.handle(context);

        assertInstanceOf(ReviewerOutcome.Completed.class, outcome);
        var completed = (ReviewerOutcome.Completed) outcome;
        assertEquals(1, completed.findings().size());
        assertEquals(ReviewFinding.Severity.HIGH, completed.findings().get(0).severity());
        assertEquals("src/Api.java", completed.findings().get(0).filePath());
    }

    @Test
    void declinesWhenNoReviewableFiles() {
        var agent = createTestAgent("{}");
        var diff = new PrDiff("org/repo", 42, "base", "head",
                              List.of(new PrDiff.FileDiff("image.png", "modified", null, 0, 0)),
                              false);
        var context = new ReviewContext(samplePr(), diff);

        var outcome = agent.handle(context);
        assertInstanceOf(ReviewerOutcome.Declined.class, outcome);
    }

    @Test
    void filtersHallucinatedFilePaths() {
        var json = """
                   {"findings": [
                     {"severity": "HIGH", "category": "injection",
                      "filePath": "src/Api.java", "lineRange": null,
                      "message": "real finding", "confidence": 0.9},
                     {"severity": "LOW", "category": "naming",
                      "filePath": "src/NotInDiff.java", "lineRange": null,
                      "message": "hallucinated file", "confidence": 0.5}
                   ]}""";

        var agent   = createTestAgent(json);
        var diff    = sampleDiff("src/Api.java", "+ code");
        var context = new ReviewContext(samplePr(), diff);

        var outcome = agent.handle(context);
        assertInstanceOf(ReviewerOutcome.Completed.class, outcome);
        var findings = ((ReviewerOutcome.Completed) outcome).findings();
        assertEquals(1, findings.size());
        assertEquals("src/Api.java", findings.get(0).filePath());
    }

    @Test
    void returnsFailedWhenAllBatchesFail() {
        ChatModel failingModel = new ChatModel() {
            @Override public ChatResponse doChat(ChatRequest request) {
                throw new RuntimeException("API down");
            }
        };

        var agent   = new TestLlmReviewerAgent(failingModel);
        var diff    = sampleDiff("src/A.java", "+ code");
        var context = new ReviewContext(samplePr(), diff);

        var outcome = agent.handle(context);
        assertInstanceOf(ReviewerOutcome.Failed.class, outcome);
    }

    @Test
    void returnsFailedWhenDiffIsNull() {
        var agent   = createTestAgent("{}");
        var context = new ReviewContext(samplePr(), null);

        var outcome = agent.handle(context);
        assertInstanceOf(ReviewerOutcome.Failed.class, outcome);
    }


    private LlmReviewerAgent createTestAgent(String jsonResponse) {
        ChatModel mockModel = new ChatModel() {
            @Override public ChatResponse doChat(ChatRequest request) {
                return ChatResponse.builder()
                        .aiMessage(AiMessage.from(jsonResponse))
                        .tokenUsage(new TokenUsage(100, 80))
                        .build();
            }
        };
        return new TestLlmReviewerAgent(mockModel);
    }

    private PrDiff sampleDiff(String path, String patch) {
        return new PrDiff("org/repo", 42, "base", "head",
                          List.of(new PrDiff.FileDiff(path, "modified", patch, 1, 0)),
                          false);
    }

    private PrPayload samplePr() {
        return new PrPayload("org/repo", 42, "head", "main",
                             50, "alice", 1L, List.of("src/Api.java"));
    }

    static class TestLlmReviewerAgent extends LlmReviewerAgent {
        private final ChatModel model;

        TestLlmReviewerAgent(ChatModel model) {
            this.model = model;
        }

        @Override
        protected ChatModel chatModel() {return model;}

        @Override
        protected AgentRegistry agentRegistry() {return null;}

        @Override
        public String capability()              {return "test-review";}

        @Override
        protected String agentId()              {return "test-agent";}

        @Override
        protected String systemPromptBody() {
            return "You are a test reviewer.";
        }
    }
}
