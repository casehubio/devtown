package io.casehub.devtown.app.merge;

import io.casehub.platform.api.confirmation.ConfirmationResult;
import io.casehub.platform.api.confirmation.OperationConfirmationProvider;
import io.casehub.platform.api.confirmation.OperationDescriptor;
import io.casehub.work.api.WorkItem;
import io.casehub.work.api.WorkItemCreateRequest;
import io.casehub.work.api.WorkItemPriority;
import io.casehub.work.api.WorkItemStatus;
import io.casehub.work.runtime.service.WorkItemService;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class WorkItemConfirmationProvider implements OperationConfirmationProvider {

    private static final Logger LOG = Logger.getLogger(WorkItemConfirmationProvider.class);
    private static final long POLL_INTERVAL_MS = 500;
    private static final Duration CONFIRMATION_TIMEOUT = Duration.ofMinutes(5);

    private final WorkItemService workItemService;

    public WorkItemConfirmationProvider(WorkItemService workItemService) {
        this.workItemService = workItemService;
    }

    @Override
    public ConfirmationResult confirm(String actorId, String tenancyId, OperationDescriptor operation) {
        WorkItemCreateRequest request = WorkItemCreateRequest.builder()
                .title("Confirm: " + operation.summary())
                .description(operation.summary())
                .types(List.of("devtown/confirmation"))
                .priority(WorkItemPriority.HIGH)
                .createdBy(actorId)
                .callerRef("confirmation:" + UUID.randomUUID())
                .payload(operation.metadata().toString())
                .build();

        WorkItem workItem = workItemService.createInTenantContext(tenancyId, request);
        LOG.infof("Confirmation work item %s created for operation: %s", workItem.id(), operation.summary());

        return awaitTerminal(workItem.id());
    }

    private ConfirmationResult awaitTerminal(UUID workItemId) {
        Instant deadline = Instant.now().plus(CONFIRMATION_TIMEOUT);
        while (Instant.now().isBefore(deadline)) {
            WorkItem item = workItemService.findById(workItemId)
                    .orElseThrow(() -> new IllegalStateException("Confirmation work item " + workItemId + " not found"));

            if (item.status().isTerminal()) {
                return mapStatus(item.status());
            }

            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return ConfirmationResult.DENIED;
            }
        }
        LOG.warnf("Confirmation timed out after %s for work item %s", CONFIRMATION_TIMEOUT, workItemId);
        return ConfirmationResult.EXPIRED;
    }

    private static ConfirmationResult mapStatus(WorkItemStatus status) {
        return switch (status) {
            case COMPLETED -> ConfirmationResult.CONFIRMED;
            case EXPIRED -> ConfirmationResult.EXPIRED;
            default -> ConfirmationResult.DENIED;
        };
    }
}
