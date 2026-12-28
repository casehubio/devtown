package io.casehub.devtown.app.api;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class NarrativeResourceTest {

    @Test
    void getNarrativeForNonExistingCaseReturnsEmptyState() {
        given()
            .when().get("/api/devtown/reviews/{caseId}/narrative", "non-existing-case-999")
            .then()
            .statusCode(200)
            .contentType("application/json")
            .body("steps", hasSize(0))
            .body("narrative.explanation", equalTo(""));
    }

    @Test
    void narrativeResponseHasCorrectStructure() {
        given()
            .when().get("/api/devtown/reviews/{caseId}/narrative", "non-existing-case-998")
            .then()
            .statusCode(200)
            .body("steps", notNullValue())
            .body("narrative", notNullValue())
            .body("narrative.explanation", notNullValue())
            .body("narrative.evidenceSources", notNullValue())
            .body("narrative.confidence", notNullValue());
    }
}
