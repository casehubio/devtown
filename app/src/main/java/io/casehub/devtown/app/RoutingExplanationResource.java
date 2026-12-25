package io.casehub.devtown.app;

import io.casehub.devtown.review.narrative.RoutingExplanationService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/v1/reviews/{caseId}/routing-explanation")
@Produces(MediaType.APPLICATION_JSON)
@io.casehub.platform.api.mcp.HandWrittenEndpoint("read-only query endpoint for routing explanation signals")
public class RoutingExplanationResource {

    @Inject
    RoutingExplanationService explanationService;

    @GET
    public java.util.Map<String, Object> getExplanation(@PathParam("caseId") String caseId) {
        var summary = explanationService.getSummary(caseId);
        var signals = explanationService.getSignals(caseId);
        return java.util.Map.of(
            "caseId", caseId,
            "summary", summary,
            "signalCount", signals.size()
        );
    }
}
