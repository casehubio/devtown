package io.casehub.devtown.app.channel;

import io.casehub.engine.common.spi.event.CaseLifecycleEvent;
import io.casehub.qhorus.api.channel.Channel;
import io.casehub.qhorus.api.channel.ChannelMembership;
import io.casehub.qhorus.api.channel.FindOrCreateResult;
import io.casehub.qhorus.api.channel.MembershipManager;
import io.casehub.qhorus.runtime.channel.ChannelService;
import io.casehub.work.api.WorkItem;
import io.casehub.work.api.WorkItemLifecycleEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PrChannelLifecycleServiceTest {

    private PrChannelLifecycleService service;
    private ChannelService channelService;
    private MembershipManager membershipManager;

    @BeforeEach
    void setUp() {
        channelService = mock(ChannelService.class);
        membershipManager = mock(MembershipManager.class);
        service = new PrChannelLifecycleService();
        service.channelService = channelService;
        service.membershipManager = membershipManager;
    }

    @Test
    void onReviewerAssigned_createsChannelAndAddsMember() {
        UUID channelId = UUID.randomUUID();
        Channel ch = Channel.builder("pr-review-owner-repo-42/discussion").id(channelId).build();
        when(channelService.findOrCreate(any())).thenReturn(new FindOrCreateResult(ch, true));
        when(membershipManager.join(eq(channelId), eq("reviewer-1")))
                .thenReturn(new ChannelMembership(1L, channelId, "reviewer-1", null, null, null, null));

        WorkItem wi = mock(WorkItem.class);
        when(wi.scope()).thenReturn("owner/repo#42");
        WorkItemLifecycleEvent event = mock(WorkItemLifecycleEvent.class);
        when(event.type()).thenReturn("work-item.created");
        when(event.types()).thenReturn(List.of("human-decision:pr-approval"));
        when(event.assigneeId()).thenReturn("reviewer-1");
        when(event.workItem()).thenReturn(wi);

        service.onReviewerAssigned(event);

        verify(channelService).findOrCreate(any());
        verify(membershipManager).join(channelId, "reviewer-1");
    }

    @Test
    void onReviewerAssigned_ignoresNonCreatedEvents() {
        WorkItemLifecycleEvent event = mock(WorkItemLifecycleEvent.class);
        when(event.type()).thenReturn("work-item.completed");

        service.onReviewerAssigned(event);

        verify(channelService, never()).findOrCreate(any());
    }

    @Test
    void onReviewerAssigned_ignoresNonApprovalTypes() {
        WorkItemLifecycleEvent event = mock(WorkItemLifecycleEvent.class);
        when(event.type()).thenReturn("work-item.created");
        when(event.types()).thenReturn(List.of("code-analysis"));

        service.onReviewerAssigned(event);

        verify(channelService, never()).findOrCreate(any());
    }

    @Test
    void onCaseLifecycle_archivesChannelOnCompleted() {
        UUID channelId = UUID.randomUUID();
        Channel ch = Channel.builder("pr-review-42/discussion").id(channelId).paused(false).build();
        when(channelService.findByName("pr-review-42/discussion")).thenReturn(Optional.of(ch));

        CaseLifecycleEvent event = caseEvent("COMPLETED", "pr-review-42");

        service.onCaseLifecycle(event);

        verify(channelService).pause(channelId);
    }

    @Test
    void onCaseLifecycle_archivesChannelOnCancelled() {
        UUID channelId = UUID.randomUUID();
        Channel ch = Channel.builder("pr-review-42/discussion").id(channelId).paused(false).build();
        when(channelService.findByName("pr-review-42/discussion")).thenReturn(Optional.of(ch));

        CaseLifecycleEvent event = caseEvent("CANCELLED", "pr-review-42");

        service.onCaseLifecycle(event);

        verify(channelService).pause(channelId);
    }

    @Test
    void onCaseLifecycle_ignoresAlreadyPausedChannel() {
        UUID channelId = UUID.randomUUID();
        Channel ch = Channel.builder("pr-review-42/discussion").id(channelId).paused(true).build();
        when(channelService.findByName("pr-review-42/discussion")).thenReturn(Optional.of(ch));

        CaseLifecycleEvent event = caseEvent("COMPLETED", "pr-review-42");

        service.onCaseLifecycle(event);

        verify(channelService, never()).pause(any());
    }

    @Test
    void onCaseLifecycle_ignoresNonTerminalStatuses() {
        CaseLifecycleEvent event = caseEvent("ACTIVE", "pr-review-42");

        service.onCaseLifecycle(event);

        verify(channelService, never()).findByName(any());
    }

    @Test
    void onCaseLifecycle_ignoresNonPrNamespaces() {
        CaseLifecycleEvent event = caseEvent("COMPLETED", "devtown-ops");

        service.onCaseLifecycle(event);

        verify(channelService, never()).findByName(any());
    }

    private static CaseLifecycleEvent caseEvent(String status, String namespace) {
        return new CaseLifecycleEvent(
                UUID.randomUUID(), null, null, null, status,
                null, null, null, null, namespace,
                null, null, null);
    }
}
