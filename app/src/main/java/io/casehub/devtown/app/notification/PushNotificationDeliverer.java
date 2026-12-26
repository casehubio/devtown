package io.casehub.devtown.app.notification;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.casehub.pages.push.EventBroadcaster;
import io.casehub.platform.api.delivery.DeliveryResult;
import io.casehub.platform.api.delivery.NotificationDeliverer;
import io.casehub.platform.api.notification.NotificationInput;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.util.LinkedHashMap;

@ApplicationScoped
public class PushNotificationDeliverer implements NotificationDeliverer {

    private static final Logger LOG = Logger.getLogger(PushNotificationDeliverer.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final EventBroadcaster broadcaster;

    public PushNotificationDeliverer(EventBroadcaster broadcaster) {
        this.broadcaster = broadcaster;
    }

    @Override
    public String channelId() {
        return "push";
    }

    @Override
    public DeliveryResult deliver(NotificationInput notification) {
        String topic = "notifications:%s:%s".formatted(
                notification.tenancyId(), notification.userId());
        try {
            var payload = new LinkedHashMap<String, Object>();
            payload.put("title", notification.title());
            payload.put("body", notification.body());
            payload.put("category", notification.category());
            payload.put("severity", notification.severity().name());
            payload.put("actionUrl", notification.actionUrl());
            payload.put("timestamp", Instant.now().toString());

            String json = MAPPER.writeValueAsString(payload);
            long seq = broadcaster.broadcast(topic, json);
            return new DeliveryResult(true, null, String.valueOf(seq));
        } catch (JsonProcessingException e) {
            LOG.warnf("Failed to serialize notification for topic %s: %s", topic, e.getMessage());
            return new DeliveryResult(false, e.getMessage());
        } catch (Exception e) {
            LOG.warnf("Failed to deliver notification to push topic %s: %s", topic, e.getMessage());
            return new DeliveryResult(false, e.getMessage());
        }
    }
}
