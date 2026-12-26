package io.casehub.devtown.app.api;

import io.casehub.ledger.api.model.LedgerEntry;
import io.casehub.ledger.api.model.LedgerEntryType;
import io.casehub.ledger.api.spi.LedgerEntryRepository;
import io.casehub.ledger.runtime.service.LedgerVerificationService;
import io.casehub.platform.api.identity.ActorType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuditTrailResourceTest {

    private LedgerEntryRepository ledgerRepo;
    private LedgerVerificationService verificationService;
    private AuditTrailResource resource;

    @BeforeEach
    void setUp() {
        ledgerRepo = mock(LedgerEntryRepository.class);
        verificationService = mock(LedgerVerificationService.class);
        resource = new AuditTrailResource();
        resource.ledgerRepo = ledgerRepo;
        resource.verificationService = verificationService;
    }

    @Test
    void entries_returnsMappedDtos() {
        var subjectId = UUID.randomUUID();
        var entry = createEntry(subjectId);
        when(ledgerRepo.findBySubjectId(eq(subjectId), any())).thenReturn(List.of(entry));

        var result = resource.entries(subjectId);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).subjectId()).isEqualTo(subjectId);
        assertThat(result.get(0).entryType()).isEqualTo("EVENT");
        assertThat(result.get(0).actorType()).isEqualTo("AGENT");
        assertThat(result.get(0).actorId()).isEqualTo("reviewer-1");
    }

    @Test
    void entries_emptyList() {
        var subjectId = UUID.randomUUID();
        when(ledgerRepo.findBySubjectId(eq(subjectId), any())).thenReturn(List.of());

        var result = resource.entries(subjectId);

        assertThat(result).isEmpty();
    }

    @Test
    void verify_returnsVerificationStatus() {
        var subjectId = UUID.randomUUID();
        when(verificationService.verify(eq(subjectId), any())).thenReturn(true);
        when(verificationService.treeRoot(eq(subjectId), any())).thenReturn("abc123hash");

        var result = resource.verify(subjectId);

        assertThat(result.verified()).isTrue();
        assertThat(result.treeRoot()).isEqualTo("abc123hash");
        assertThat(result.subjectId()).isEqualTo(subjectId.toString());
    }

    @Test
    void attestations_emptyList() {
        var entryId = UUID.randomUUID();
        when(ledgerRepo.findAttestationsByEntryId(eq(entryId), any())).thenReturn(List.of());

        var result = resource.attestations(entryId);

        assertThat(result).isEmpty();
    }

    private static LedgerEntry createEntry(UUID subjectId) {
        var entry = new LedgerEntry() {};
        entry.id = UUID.randomUUID();
        entry.subjectId = subjectId;
        entry.tenancyId = "default";
        entry.sequenceNumber = 1;
        entry.entryType = LedgerEntryType.EVENT;
        entry.actorId = "reviewer-1";
        entry.actorType = ActorType.AGENT;
        entry.actorRole = "reviewer";
        entry.occurredAt = Instant.now();
        entry.digest = "sha256:abc";
        entry.traceId = "trace-1";
        return entry;
    }
}
