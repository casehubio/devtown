package io.casehub.devtown.app.api;

import io.casehub.ledger.api.model.LedgerEntry;
import io.casehub.ledger.api.spi.LedgerEntryRepository;
import io.casehub.ledger.runtime.service.LedgerVerificationService;
import io.casehub.platform.api.identity.TenancyConstants;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Path("/api/v1/ledger")
@Produces(MediaType.APPLICATION_JSON)
@io.casehub.platform.api.mcp.HandWrittenEndpoint("ledger audit trail — entries, verification, attestations")
public class AuditTrailResource {

    @Inject
    LedgerEntryRepository ledgerRepo;

    @Inject
    LedgerVerificationService verificationService;

    public record EntryDto(
        UUID id, UUID subjectId, String tenancyId, int sequenceNumber,
        String entryType, String actorId, String actorType, String actorRole,
        Instant occurredAt, String digest, String traceId, UUID causedByEntryId,
        Map<String, Object> payload
    ) {}

    public record VerificationDto(String subjectId, String treeRoot, boolean verified) {}

    public record AttestationDto(
        UUID id, UUID ledgerEntryId, UUID subjectId, String attestorId,
        String attestorType, String verdict, String evidence,
        double confidence, String capabilityTag, Instant occurredAt
    ) {}

    @GET
    @Path("/entries")
    @Transactional
    public List<EntryDto> entries(@QueryParam("subjectId") @NotNull UUID subjectId) {
        var tenancyId = TenancyConstants.DEFAULT_TENANT_ID;
        var entries = ledgerRepo.findBySubjectId(subjectId, tenancyId);
        return entries.stream().map(AuditTrailResource::toEntryDto).toList();
    }

    @GET
    @Path("/verify")
    @Transactional
    public VerificationDto verify(@QueryParam("subjectId") @NotNull UUID subjectId) {
        var tenancyId = TenancyConstants.DEFAULT_TENANT_ID;
        boolean verified = verificationService.verify(subjectId, tenancyId);
        String treeRoot = verificationService.treeRoot(subjectId, tenancyId);
        return new VerificationDto(subjectId.toString(), treeRoot, verified);
    }

    @GET
    @Path("/entries/{entryId}/attestations")
    @Transactional
    public List<AttestationDto> attestations(@PathParam("entryId") UUID entryId) {
        var tenancyId = TenancyConstants.DEFAULT_TENANT_ID;
        return ledgerRepo.findAttestationsByEntryId(entryId, tenancyId).stream()
            .map(a -> new AttestationDto(
                a.id, a.ledgerEntryId, a.subjectId, a.attestorId,
                a.attestorType != null ? a.attestorType.name() : null,
                a.verdict != null ? a.verdict.name() : null,
                a.evidence, a.confidence, a.capabilityTag, a.occurredAt))
            .toList();
    }

    private static EntryDto toEntryDto(LedgerEntry e) {
        return new EntryDto(
            e.id, e.subjectId, e.tenancyId, e.sequenceNumber,
            e.entryType != null ? e.entryType.name() : null,
            e.actorId,
            e.actorType != null ? e.actorType.name() : null,
            e.actorRole, e.occurredAt, e.digest, e.traceId,
            e.causedByEntryId, e.domainData);
    }
}
