package io.casehub.devtown.app.channel;

import io.casehub.engine.common.spi.event.CaseLifecycleEvent;
import io.casehub.qhorus.api.channel.ChannelCreateRequest;
import io.casehub.qhorus.api.channel.ChannelSemantic;
import io.casehub.qhorus.api.channel.MembershipManager;
import io.casehub.qhorus.runtime.channel.ChannelService;
import io.casehub.work.api.WorkItemLifecycleEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import java.util.List;
import java.util.Set;

import static io.casehub.qhorus.api.message.MessageType.COMMAND;
import static io.casehub.qhorus.api.message.MessageType.DONE;
import static io.casehub.qhorus.api.message.MessageType.EVENT;
import static io.casehub.qhorus.api.message.MessageType.STATUS;

@ApplicationScoped
public class PrChannelLifecycleService {

    private static final Logger LOG = Logger.getLogger(PrChannelLifecycleService.class);
    static final String CHANNEL_PREFIX = "pr-review-";

    @Inject ChannelService channelService;
    @Inject MembershipManager membershipManager;

    @Transactional(Transactional.TxType.NOT_SUPPORTED)
    void onReviewerAssigned(
            @Observes(during = TransactionPhase.AFTER_SUCCESS) WorkItemLifecycleEvent event) {
        if (!event.type().endsWith(".created")) return;
        if (event.types() == null || !event.types().contains("human-decision:pr-approval")) return;

        String channelName = channelNameFor(event);
        if (channelName == null) return;

        var result = channelService.findOrCreate(new ChannelCreateRequest(
                channelName, "PR review discussion",
                ChannelSemantic.APPEND,
                List.of(), List.of(),
                null, null, null,
                Set.of(COMMAND, STATUS, DONE, EVENT),
                null, null, null, null, null, null));

        if (result.wasCreated()) {
            LOG.infof("Created PR channel: %s", channelName);
        }

        String reviewerId = event.assigneeId();
        if (reviewerId != null) {
            try {
                membershipManager.join(result.channel().id(), reviewerId);
                LOG.infof("Added reviewer %s to channel %s", reviewerId, channelName);
            } catch (Exception e) {
                LOG.warnf("Could not add reviewer %s to channel %s: %s",
                        reviewerId, channelName, e.getMessage());
            }
        }
    }

    @Transactional(Transactional.TxType.NOT_SUPPORTED)
    void onCaseLifecycle(@ObservesAsync CaseLifecycleEvent event) {
        if (event.caseStatus() == null) return;
        if (!"COMPLETED".equals(event.caseStatus()) && !"CANCELLED".equals(event.caseStatus())) return;

        String namespace = event.namespace();
        if (namespace == null || !namespace.startsWith("pr-review")) return;

        String channelName = CHANNEL_PREFIX + extractPrIdentifier(namespace) + "/discussion";
        channelService.findByName(channelName).ifPresent(ch -> {
            if (!ch.paused()) {
                channelService.pause(ch.id());
                LOG.infof("Archived channel %s (case %s)", channelName, event.caseStatus());
            }
        });
    }

    private String channelNameFor(WorkItemLifecycleEvent event) {
        if (event.workItem() == null || event.workItem().scope() == null) return null;
        String scope = event.workItem().scope();
        return CHANNEL_PREFIX + sanitize(scope) + "/discussion";
    }

    private String extractPrIdentifier(String namespace) {
        if (namespace.startsWith("pr-review-")) {
            return namespace.substring("pr-review-".length());
        }
        return namespace;
    }

    static String sanitize(String input) {
        return input.toLowerCase()
                .replace('#', '-')
                .replaceAll("[^a-z0-9/\\-]", "-")
                .replaceAll("-+", "-")
                .replaceAll("(^-|-$)", "");
    }
}
