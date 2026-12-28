package io.casehub.devtown.app.notification;

import io.casehub.platform.api.notification.NotificationStore;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
class NotificationStoreVerificationTest {

    @Inject
    NotificationStore notificationStore;

    @Test
    void platformNotificationStoreIsInjectable() {
        assertNotNull(notificationStore, "Platform NotificationStore must be available via CDI");
    }
}
