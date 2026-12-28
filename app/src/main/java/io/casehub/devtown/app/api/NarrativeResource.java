package io.casehub.devtown.app.api;

import io.casehub.devtown.app.api.dto.NarrativeState;
import io.casehub.devtown.review.narrative.RoutingExplanationService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/devtown/reviews/{caseId}/narrative")
@Produces(MediaType.APPLICATION_JSON)
@io.casehub.platform.api.mcp.HandWrittenEndpoint("read-only query endpoint for review decision narrative")
public class NarrativeResource {

    @Inject RoutingExplanationService explanationService;
    @Inject NarrativeAdapterService adapter;

    @GET
    public NarrativeState getNarrative(@PathParam("caseId") String caseId) {
        var signals = explanationService.getSignals(caseId);
        var textSummary = explanationService.getSummary(caseId);
        if (signals.isEmpty()) {
            return NarrativeState.empty();
        }
        return adapter.adapt(caseId, signals, textSummary);
    }
}
