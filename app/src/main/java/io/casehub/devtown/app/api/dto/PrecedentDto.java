package io.casehub.devtown.app.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.casehub.devtown.domain.cbr.Precedent;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record PrecedentDto(
        String caseId,
        double similarity,
        String outcome,
        long resolutionTime
) {
    public static PrecedentDto from(Precedent p) {
        return new PrecedentDto(
                p.caseId().toString(),
                p.similarity().score(),
                p.outcome(),
                p.completionTime() != null ? p.completionTime().toSeconds() : 0
        );
    }
}
