package io.casehub.devtown.app.merge;

import io.casehub.platform.api.confirmation.ConfirmationResult;
import io.casehub.platform.api.confirmation.OperationDescriptor;
import io.casehub.work.api.WorkItem;
import io.casehub.work.api.WorkItemCreateRequest;
import io.casehub.work.api.WorkItemStatus;
import io.casehub.work.runtime.service.WorkItemService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WorkItemConfirmationProviderTest {

    private WorkItemService workItemService;
    private WorkItemConfirmationProvider provider;

    @BeforeEach
    void setUp() {
        workItemService = mock(WorkItemService.class);
        provider = new WorkItemConfirmationProvider(workItemService);
    }

    @Test
    void confirm_completedWorkItem_returnsConfirmed() {
        UUID workItemId = UUID.randomUUID();
        WorkItem created = workItem(workItemId, WorkItemStatus.PENDING);
        WorkItem completed = workItem(workItemId, WorkItemStatus.COMPLETED);
        when(workItemService.createInTenantContext(eq("tenant-1"), any(WorkItemCreateRequest.class)))
                .thenReturn(created);
        when(workItemService.findById(workItemId))
                .thenReturn(Optional.of(completed));

        var result = provider.confirm("actor-1", "tenant-1",
                new OperationDescriptor("Merge PR #42 to main", Map.of()));

        assertThat(result).isEqualTo(ConfirmationResult.CONFIRMED);
        verify(workItemService).createInTenantContext(eq("tenant-1"), argThat(req ->
                req.title.contains("Merge PR #42 to main")));
    }

    @Test
    void confirm_rejectedWorkItem_returnsDenied() {
        UUID workItemId = UUID.randomUUID();
        WorkItem created = workItem(workItemId, WorkItemStatus.PENDING);
        WorkItem rejected = workItem(workItemId, WorkItemStatus.REJECTED);
        when(workItemService.createInTenantContext(eq("tenant-1"), any(WorkItemCreateRequest.class)))
                .thenReturn(created);
        when(workItemService.findById(workItemId))
                .thenReturn(Optional.of(rejected));

        var result = provider.confirm("actor-1", "tenant-1",
                new OperationDescriptor("Force-push to main", Map.of()));

        assertThat(result).isEqualTo(ConfirmationResult.DENIED);
    }

    @Test
    void confirm_expiredWorkItem_returnsExpired() {
        UUID workItemId = UUID.randomUUID();
        WorkItem created = workItem(workItemId, WorkItemStatus.PENDING);
        WorkItem expired = workItem(workItemId, WorkItemStatus.EXPIRED);
        when(workItemService.createInTenantContext(eq("tenant-1"), any(WorkItemCreateRequest.class)))
                .thenReturn(created);
        when(workItemService.findById(workItemId))
                .thenReturn(Optional.of(expired));

        var result = provider.confirm("actor-1", "tenant-1",
                new OperationDescriptor("Delete branch feature/x", Map.of()));

        assertThat(result).isEqualTo(ConfirmationResult.EXPIRED);
    }

    @Test
    void confirm_cancelledWorkItem_returnsDenied() {
        UUID workItemId = UUID.randomUUID();
        WorkItem created = workItem(workItemId, WorkItemStatus.PENDING);
        WorkItem cancelled = workItem(workItemId, WorkItemStatus.CANCELLED);
        when(workItemService.createInTenantContext(eq("tenant-1"), any(WorkItemCreateRequest.class)))
                .thenReturn(created);
        when(workItemService.findById(workItemId))
                .thenReturn(Optional.of(cancelled));

        var result = provider.confirm("actor-1", "tenant-1",
                new OperationDescriptor("Delete branch feature/x", Map.of()));

        assertThat(result).isEqualTo(ConfirmationResult.DENIED);
    }

    @Test
    void confirm_setsCallerRefWithPrefix() {
        UUID workItemId = UUID.randomUUID();
        WorkItem created = workItem(workItemId, WorkItemStatus.PENDING);
        WorkItem completed = workItem(workItemId, WorkItemStatus.COMPLETED);
        when(workItemService.createInTenantContext(anyString(), any(WorkItemCreateRequest.class)))
                .thenReturn(created);
        when(workItemService.findById(workItemId))
                .thenReturn(Optional.of(completed));

        provider.confirm("actor-1", "tenant-1",
                new OperationDescriptor("Merge PR #42", Map.of()));

        verify(workItemService).createInTenantContext(eq("tenant-1"), argThat(req ->
                req.callerRef != null && req.callerRef.startsWith("confirmation:")));
    }

    private static WorkItem workItem(UUID id, WorkItemStatus status) {
        return WorkItem.builder()
                .id(id)
                .title("Confirm operation")
                .status(status)
                .createdBy("system")
                .build();
    }
}
