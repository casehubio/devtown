package io.casehub.devtown.app.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.casehub.devtown.app.api.dto.PrecedentDto;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PrecedentSerializationTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void caseIdSerializesAsString() throws Exception {
        var dto = new PrecedentDto("550e8400-e29b-41d4-a716-446655440000", 0.85, "approved", 3600);
        JsonNode node = mapper.valueToTree(dto);
        assertTrue(node.get("caseId").isTextual());
        assertEquals("550e8400-e29b-41d4-a716-446655440000", node.get("caseId").asText());
    }

    @Test
    void similaritySerializesAsFlatNumber() throws Exception {
        var dto = new PrecedentDto("case-1", 0.92, "approved", 7200);
        JsonNode node = mapper.valueToTree(dto);
        assertTrue(node.get("similarity").isNumber());
        assertEquals(0.92, node.get("similarity").asDouble(), 0.001);
    }

    @Test
    void resolutionTimeSerializesAsNumericSeconds() throws Exception {
        var dto = new PrecedentDto("case-1", 0.5, "merged", 86400);
        JsonNode node = mapper.valueToTree(dto);
        assertTrue(node.get("resolutionTime").isNumber());
        assertEquals(86400, node.get("resolutionTime").asLong());
    }

    @Test
    void nullOutcomeSerializesAsNull() throws Exception {
        var dto = new PrecedentDto("case-1", 0.5, null, 3600);
        String json = mapper.writeValueAsString(dto);
        JsonNode node = mapper.readTree(json);
        assertTrue(node.has("outcome"));
        assertTrue(node.get("outcome").isNull());
    }

    @Test
    void fieldNamesMatchMosaicContract() throws Exception {
        var dto = new PrecedentDto("case-1", 0.5, "approved", 3600);
        JsonNode node = mapper.valueToTree(dto);
        assertNotNull(node.get("caseId"), "must be caseId not case_id");
        assertNotNull(node.get("similarity"));
        assertNotNull(node.get("outcome"));
        assertNotNull(node.get("resolutionTime"), "must be resolutionTime not resolution_time");
    }

    @Test
    void fromDomainPrecedentFlattensCorrectly() {
        var similarity = new io.casehub.devtown.domain.cbr.SimilarityScore(0.85, java.util.Map.of("feature-a", 0.9));
        var precedent = new io.casehub.devtown.domain.cbr.Precedent(
                java.util.UUID.fromString("550e8400-e29b-41d4-a716-446655440000"),
                similarity,
                null, "approved", java.util.Map.of(),
                java.time.Duration.ofHours(2)
        );
        var dto = PrecedentDto.from(precedent);
        assertEquals("550e8400-e29b-41d4-a716-446655440000", dto.caseId());
        assertEquals(0.85, dto.similarity(), 0.001);
        assertEquals("approved", dto.outcome());
        assertEquals(7200, dto.resolutionTime());
    }

    @Test
    void fromDomainPrecedentHandlesNullCompletionTime() {
        var similarity = new io.casehub.devtown.domain.cbr.SimilarityScore(0.5, java.util.Map.of());
        var precedent = new io.casehub.devtown.domain.cbr.Precedent(
                java.util.UUID.randomUUID(),
                similarity,
                null, null, java.util.Map.of(),
                null
        );
        var dto = PrecedentDto.from(precedent);
        assertEquals(0, dto.resolutionTime());
        assertNull(dto.outcome());
    }
}
