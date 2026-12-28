package io.casehub.devtown.app.api.dto;

import io.casehub.qhorus.api.channel.ChannelMembership;

import java.time.Instant;

public record ChannelMemberDto(
        String memberId,
        String role,
        Instant joinedAt) {

    public static ChannelMemberDto from(ChannelMembership m) {
        return new ChannelMemberDto(
                m.memberId(),
                m.role() != null ? m.role().name() : null,
                m.joinedAt());
    }
}
