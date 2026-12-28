package io.casehub.devtown.app.api.dto;

import io.casehub.qhorus.api.message.Message;

import java.time.Instant;
import java.util.UUID;

public record ChannelMessageDto(
        Long id,
        UUID channelId,
        String sender,
        String type,
        String content,
        String correlationId,
        Long inReplyTo,
        int replyCount,
        Instant createdAt) {

    public static ChannelMessageDto from(Message msg) {
        return new ChannelMessageDto(
                msg.id(),
                msg.channelId(),
                msg.sender(),
                msg.messageType() != null ? msg.messageType().name() : null,
                msg.content(),
                msg.correlationId(),
                msg.inReplyTo(),
                msg.replyCount(),
                msg.createdAt());
    }
}
