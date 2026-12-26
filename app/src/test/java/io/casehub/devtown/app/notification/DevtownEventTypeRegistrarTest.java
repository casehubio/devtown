package io.casehub.devtown.app.notification;

import io.casehub.platform.api.subscription.EventTypeDescriptor;
import io.casehub.platform.api.subscription.EventTypeRegistry;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DevtownEventTypeRegistrarTest {

    @Test
    void registersSlaBreach() {
        EventTypeRegistry registry = mock(EventTypeRegistry.class);
        new DevtownEventTypeRegistrar(registry);
        verify(registry).register(argThat(d -> "devtown.sla.breach".equals(d.eventType())));
    }

    @Test
    void registersMergeSuccess() {
        EventTypeRegistry registry = mock(EventTypeRegistry.class);
        new DevtownEventTypeRegistrar(registry);
        verify(registry).register(argThat(d -> "devtown.merge.completed".equals(d.eventType())));
    }

    @Test
    void registersReviewCompleted() {
        EventTypeRegistry registry = mock(EventTypeRegistry.class);
        new DevtownEventTypeRegistrar(registry);
        verify(registry).register(argThat(d -> "devtown.review.completed".equals(d.eventType())));
    }

    @Test
    void registersMergeQueueStateChange() {
        EventTypeRegistry registry = mock(EventTypeRegistry.class);
        new DevtownEventTypeRegistrar(registry);
        verify(registry).register(argThat(d -> "devtown.queue.state".equals(d.eventType())));
    }
}
