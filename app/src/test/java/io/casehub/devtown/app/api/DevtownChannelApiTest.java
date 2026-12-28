package io.casehub.devtown.app.api;

import io.casehub.devtown.app.api.dto.ChannelDto;
import io.casehub.devtown.app.api.dto.ChannelMemberDto;
import io.casehub.devtown.app.api.dto.ChannelMessageDto;
import io.casehub.qhorus.api.channel.Channel;
import io.casehub.qhorus.api.channel.ChannelMembership;
import io.casehub.qhorus.api.channel.ChannelSemantic;
import io.casehub.qhorus.api.channel.MemberRole;
import io.casehub.qhorus.api.channel.MembershipManager;
import io.casehub.qhorus.api.channel.ReactionManager;
import io.casehub.qhorus.api.message.Message;
import io.casehub.qhorus.api.message.MessageType;
import io.casehub.qhorus.api.store.query.ChannelQuery;
import io.casehub.qhorus.runtime.channel.ChannelService;
import io.casehub.qhorus.runtime.message.MessageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DevtownChannelApiTest {

    private DevtownChannelApi api;
    private ChannelService channelService;
    private MessageService messageService;
    private MembershipManager membershipManager;
    private ReactionManager reactionManager;

    @BeforeEach
    void setUp() {
        channelService = mock(ChannelService.class);
        messageService = mock(MessageService.class);
        membershipManager = mock(MembershipManager.class);
        reactionManager = mock(ReactionManager.class);
        api = new DevtownChannelApi();
        api.channelService = channelService;
        api.messageService = messageService;
        api.membershipManager = membershipManager;
        api.reactionManager = reactionManager;
    }

    @Test
    void channels_returnsPrReviewChannelsOnly() {
        UUID id = UUID.randomUUID();
        Channel ch = Channel.builder("pr-review-42/work")
                .id(id)
                .semantic(ChannelSemantic.APPEND).paused(false).build();
        when(channelService.scan(any(ChannelQuery.class))).thenReturn(List.of(ch));

        var result = api.channels(null, 50);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).name()).isEqualTo("pr-review-42/work");
    }

    @Test
    void channel_returnsDetails() {
        UUID id = UUID.randomUUID();
        Channel ch = Channel.builder("pr-review-42/work")
                .id(id)
                .description("test channel")
                .semantic(ChannelSemantic.APPEND).paused(false).build();
        when(channelService.findById(id)).thenReturn(Optional.of(ch));

        ChannelDto dto = api.channel(id);

        assertThat(dto.id()).isEqualTo(id);
        assertThat(dto.name()).isEqualTo("pr-review-42/work");
        assertThat(dto.description()).isEqualTo("test channel");
    }

    @Test
    void channel_throwsOnNotFound() {
        UUID id = UUID.randomUUID();
        when(channelService.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> api.channel(id))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void messages_returnsHistory() {
        UUID channelId = UUID.randomUUID();
        Message msg = Message.builder()
                .id(1L).channelId(channelId).sender("reviewer-1")
                .messageType(MessageType.EVENT).content("LGTM").build();
        when(messageService.history(channelId, 0L, 50, true)).thenReturn(List.of(msg));

        List<ChannelMessageDto> result = api.messages(channelId, 0L, 50);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).sender()).isEqualTo("reviewer-1");
        assertThat(result.get(0).content()).isEqualTo("LGTM");
    }

    @Test
    void members_returnsChannelMembers() {
        UUID channelId = UUID.randomUUID();
        ChannelMembership m = new ChannelMembership(
                1L, channelId, "reviewer-1", MemberRole.PARTICIPANT,
                "default", Instant.now(), null);
        when(membershipManager.listMembers(channelId)).thenReturn(List.of(m));

        List<ChannelMemberDto> result = api.members(channelId);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).memberId()).isEqualTo("reviewer-1");
        assertThat(result.get(0).role()).isEqualTo("PARTICIPANT");
    }

    @Test
    void react_delegatesToReactionManager() {
        api.react(1L, new DevtownChannelApi.ReactionRequest("👍"));
        verify(reactionManager).react(1L, "👍");
    }

    @Test
    void unreact_delegatesToReactionManager() {
        api.unreact(1L, "👍");
        verify(reactionManager).unreact(1L, "👍");
    }
}
