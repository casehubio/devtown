package io.casehub.devtown.app.notification;

import io.casehub.pages.push.EventBroadcaster;
import io.casehub.platform.api.notification.NotificationInput;
import io.casehub.platform.api.notification.NotificationSeverity;
import io.casehub.platform.api.notification.NotificationSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.*;

class PushNotificationDelivererTest {

    private EventBroadcaster broadcaster;
    private PushNotificationDeliverer deliverer;

    @BeforeEach
    void setUp() {
        broadcaster = mock(EventBroadcaster.class);
        deliverer = new PushNotificationDeliverer(broadcaster);
    }

    @Test
    void channelId_returnsPush() {
        assertThat(deliverer.channelId()).isEqualTo("push");
    }

    @Test
    void deliver_broadcastsToUserTopic() {
        when(broadcaster.broadcast(anyString(), anyString())).thenReturn(1L);

        var result = deliverer.deliver(notification("user-1", "tenant-1", "SLA breach on PR #42"));

        assertThat(result.success()).isTrue();
        verify(broadcaster).broadcast(eq("notifications:tenant-1:user-1"), startsWith("{"));
    }

    @Test
    void deliver_payloadContainsTitleAndCategory() {
        when(broadcaster.broadcast(anyString(), anyString())).thenReturn(1L);

        deliverer.deliver(notification("user-1", "tenant-1", "PR merged successfully"));

        verify(broadcaster).broadcast(eq("notifications:tenant-1:user-1"),
                argThat(json -> json.contains("PR merged successfully") && json.contains("merge")));
    }

    @Test
    void deliver_onBroadcastFailure_returnsFailure() {
        when(broadcaster.broadcast(anyString(), anyString()))
                .thenThrow(new RuntimeException("connection lost"));

        var result = deliverer.deliver(notification("user-1", "tenant-1", "Test"));

        assertThat(result.success()).isFalse();
        assertThat(result.failureReason()).contains("connection lost");
    }

    private static NotificationInput notification(String userId, String tenancyId, String title) {
        return new NotificationInput(
                userId, tenancyId, title, null, "merge",
                NotificationSeverity.INFO, null,
                new NotificationSource("evt-1", "pr", "42", "system"),
                null);
    }
}
