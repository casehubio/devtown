package io.casehub.devtown.app.api.dto;

import io.casehub.qhorus.api.channel.Channel;

import java.time.Instant;
import java.util.UUID;

public record ChannelDto(
        UUID id,
        String name,
        String description,
        String semantic,
        boolean paused,
        Instant createdAt,
        Instant lastActivityAt) {

    public static ChannelDto from(Channel ch) {
        return new ChannelDto(
                ch.id(),
                ch.name(),
                ch.description(),
                ch.semantic() != null ? ch.semantic().name() : null,
                ch.paused(),
                ch.createdAt(),
                ch.lastActivityAt());
    }
}
