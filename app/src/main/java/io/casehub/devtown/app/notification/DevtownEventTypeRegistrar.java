package io.casehub.devtown.app.notification;

import io.casehub.platform.api.subscription.EventFieldDescriptor;
import io.casehub.platform.api.subscription.EventTypeDescriptor;
import io.casehub.platform.api.subscription.EventTypeRegistry;
import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
@Startup
public class DevtownEventTypeRegistrar {

    public DevtownEventTypeRegistrar(EventTypeRegistry registry) {
        registry.register(new EventTypeDescriptor(
                "devtown.sla.breach",
                "Merge Queue SLA Breach",
                "A pull request has exceeded its SLA wait time in the merge queue",
                List.of(
                        new EventFieldDescriptor("taskId", "Task ID", "string"),
                        new EventFieldDescriptor("breachType", "Breach Type", "string"))));

        registry.register(new EventTypeDescriptor(
                "devtown.merge.completed",
                "Merge Batch Completed",
                "A merge queue batch has completed processing",
                List.of(
                        new EventFieldDescriptor("repository", "Repository", "string"),
                        new EventFieldDescriptor("batchId", "Batch ID", "string"),
                        new EventFieldDescriptor("action", "Action", "string"))));

        registry.register(new EventTypeDescriptor(
                "devtown.review.completed",
                "Review Completed",
                "A PR review has been completed with a verdict",
                List.of(
                        new EventFieldDescriptor("caseId", "Case ID", "string"),
                        new EventFieldDescriptor("status", "Status", "string"))));

        registry.register(new EventTypeDescriptor(
                "devtown.queue.state",
                "Merge Queue State Change",
                "A pull request was enqueued, dequeued, or batch status changed",
                List.of(
                        new EventFieldDescriptor("action", "Action", "string"),
                        new EventFieldDescriptor("repository", "Repository", "string"),
                        new EventFieldDescriptor("prNumber", "PR Number", "integer"))));
    }
}
