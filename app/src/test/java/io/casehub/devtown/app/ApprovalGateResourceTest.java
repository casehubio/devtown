package io.casehub.devtown.app;

import io.casehub.work.api.WorkItem;
import io.casehub.work.api.WorkItemStatus;
import io.casehub.work.api.spi.WorkItemStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApprovalGateResourceTest {

    private WorkItemStore workItemStore;
    private ApprovalGateResource resource;

    @BeforeEach
    void setUp() {
        workItemStore = mock(WorkItemStore.class);
        resource = new ApprovalGateResource();
        resource.workItemStore = workItemStore;
    }

    @Test
    void approvalGate_pendingApproval() {
        var caseId = UUID.randomUUID();
        var workItem = mock(WorkItem.class);
        when(workItem.types()).thenReturn(Set.of("human-decision"));
        when(workItem.status()).thenReturn(WorkItemStatus.PENDING);
        when(workItem.assigneeId()).thenReturn(null);
        when(workItem.outcome()).thenReturn(null);

        when(workItemStore.findByParentIdWithStatuses(eq(caseId), any()))
            .thenReturn(List.of(workItem));

        var response = resource.getApprovalGate(caseId.toString());

        assertThat(response.caseId()).isEqualTo(caseId.toString());
        assertThat(response.outcome()).isEqualTo("IN_PROGRESS");
        assertThat(response.quorumPolicy()).isNotNull();
        assertThat(response.quorumPolicy().type()).isEqualTo("THRESHOLD");
        assertThat(response.voters()).hasSize(1);
        assertThat(response.voters().get(0).decision()).isEqualTo("PENDING");
    }

    @Test
    void approvalGate_approved() {
        var caseId = UUID.randomUUID();
        var workItem = mock(WorkItem.class);
        when(workItem.types()).thenReturn(Set.of("human-decision"));
        when(workItem.status()).thenReturn(WorkItemStatus.COMPLETED);
        when(workItem.assigneeId()).thenReturn("reviewer-1");
        when(workItem.outcome()).thenReturn("APPROVED");

        when(workItemStore.findByParentIdWithStatuses(eq(caseId), any()))
            .thenReturn(List.of(workItem));

        var response = resource.getApprovalGate(caseId.toString());

        assertThat(response.outcome()).isEqualTo("APPROVED");
        assertThat(response.voters()).hasSize(1);
        assertThat(response.voters().get(0).actorId()).isEqualTo("reviewer-1");
        assertThat(response.voters().get(0).decision()).isEqualTo("APPROVED");
    }

    @Test
    void approvalGate_noGateRequired() {
        var caseId = UUID.randomUUID();
        when(workItemStore.findByParentIdWithStatuses(eq(caseId), any()))
            .thenReturn(List.of());

        var response = resource.getApprovalGate(caseId.toString());

        assertThat(response.outcome()).isEqualTo("NOT_REQUIRED");
        assertThat(response.voters()).isEmpty();
    }

    @Test
    void approvalGate_filtersNonHumanDecisionItems() {
        var caseId = UUID.randomUUID();
        var ciItem = mock(WorkItem.class);
        when(ciItem.types()).thenReturn(Set.of("ci-check"));
        when(ciItem.status()).thenReturn(WorkItemStatus.COMPLETED);

        var gateItem = mock(WorkItem.class);
        when(gateItem.types()).thenReturn(Set.of("human-decision"));
        when(gateItem.status()).thenReturn(WorkItemStatus.PENDING);
        when(gateItem.assigneeId()).thenReturn(null);

        when(workItemStore.findByParentIdWithStatuses(eq(caseId), any()))
            .thenReturn(List.of(ciItem, gateItem));

        var response = resource.getApprovalGate(caseId.toString());

        assertThat(response.voters()).hasSize(1);
        assertThat(response.outcome()).isEqualTo("IN_PROGRESS");
    }
}
