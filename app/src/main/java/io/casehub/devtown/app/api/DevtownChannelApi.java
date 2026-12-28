package io.casehub.devtown.app.api;

import io.casehub.devtown.app.api.dto.ChannelDto;
import io.casehub.devtown.app.api.dto.ChannelMessageDto;
import io.casehub.devtown.app.api.dto.ChannelMemberDto;
import io.casehub.devtown.app.governance.PagedResult;
import io.casehub.devtown.domain.DevtownRoles;
import io.casehub.platform.api.mcp.McpDomain;
import io.casehub.platform.api.mcp.PathParam;
import io.casehub.platform.api.mcp.PlatformMutation;
import io.casehub.platform.api.mcp.PlatformQuery;
import io.casehub.platform.api.mcp.RestPath;
import io.casehub.qhorus.api.channel.Channel;
import io.casehub.qhorus.api.channel.MembershipManager;
import io.casehub.qhorus.api.channel.ReactionManager;
import io.casehub.qhorus.api.message.Message;
import io.casehub.qhorus.api.store.query.ChannelQuery;
import io.casehub.qhorus.runtime.channel.ChannelService;
import io.casehub.qhorus.runtime.message.MessageService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.QueryParam;

import java.util.List;
import java.util.UUID;

@McpDomain(value = "devtown/channels", app = "devtown", basePath = "/api/devtown/channels",
        summary = "PR review channels — list, messages, members, reactions")
@ApplicationScoped
public class DevtownChannelApi {

    static final String PR_CHANNEL_PREFIX = "pr-review-";

    @Inject ChannelService channelService;
    @Inject MessageService messageService;
    @Inject MembershipManager membershipManager;
    @Inject ReactionManager reactionManager;

    @PlatformQuery("List PR review channels")
    @RestPath("/")
    public PagedResult<ChannelDto> channels(
            @QueryParam("cursor") String cursor,
            @QueryParam("limit") @DefaultValue("50") int limit) {
        List<ChannelDto> dtos = channelService.scan(ChannelQuery.byNamePrefix(PR_CHANNEL_PREFIX))
                .stream()
                .map(ChannelDto::from)
                .toList();
        return PagedResult.paginate(dtos, cursor, limit);
    }

    @PlatformQuery("Get channel details")
    @RestPath("/{channelId}")
    public ChannelDto channel(@PathParam UUID channelId) {
        Channel ch = channelService.findById(channelId)
                .orElseThrow(() -> new IllegalArgumentException("Channel not found: " + channelId));
        return ChannelDto.from(ch);
    }

    @PlatformQuery("List channel messages")
    @RestPath("/{channelId}/messages")
    public List<ChannelMessageDto> messages(
            @PathParam UUID channelId,
            @QueryParam("afterId") @DefaultValue("0") long afterId,
            @QueryParam("limit") @DefaultValue("50") int limit) {
        return messageService.history(channelId, afterId, limit, true).stream()
                .map(ChannelMessageDto::from)
                .toList();
    }

    @PlatformMutation("Send a message to a PR review channel")
    @RestPath("/{channelId}/messages")
    @RolesAllowed({DevtownRoles.ENGINEER, DevtownRoles.SERVICE, DevtownRoles.ADMIN})
    public ChannelMessageDto sendMessage(@PathParam UUID channelId, SendMessageRequest request) {
        var dispatch = io.casehub.qhorus.api.message.MessageDispatch.builder()
                .channelId(channelId)
                .sender(request.sender())
                .type(io.casehub.qhorus.api.message.MessageType.EVENT)
                .content(request.content())
                .actorType(io.casehub.platform.api.identity.ActorType.HUMAN)
                .build();
        var result = messageService.dispatch(dispatch);
        return messageService.findById(result.messageId())
                .map(ChannelMessageDto::from)
                .orElseThrow();
    }

    @PlatformQuery("List channel members")
    @RestPath("/{channelId}/members")
    public List<ChannelMemberDto> members(@PathParam UUID channelId) {
        return membershipManager.listMembers(channelId).stream()
                .map(ChannelMemberDto::from)
                .toList();
    }

    @PlatformMutation("Join a PR review channel")
    @RestPath("/{channelId}/members")
    @RolesAllowed({DevtownRoles.ENGINEER, DevtownRoles.SERVICE, DevtownRoles.ADMIN})
    public ChannelMemberDto joinChannel(@PathParam UUID channelId, JoinChannelRequest request) {
        var membership = membershipManager.join(channelId, request.memberId());
        return ChannelMemberDto.from(membership);
    }

    @PlatformMutation("Leave a PR review channel")
    @RestPath("/{channelId}/members/{memberId}")
    @RolesAllowed({DevtownRoles.ENGINEER, DevtownRoles.SERVICE, DevtownRoles.ADMIN})
    public void leaveChannel(@PathParam UUID channelId, @PathParam String memberId) {
        membershipManager.leave(channelId, memberId);
    }

    @PlatformMutation("React to a message")
    @RestPath("/messages/{messageId}/reactions")
    @RolesAllowed({DevtownRoles.ENGINEER, DevtownRoles.SERVICE, DevtownRoles.ADMIN})
    public void react(@PathParam Long messageId, ReactionRequest request) {
        reactionManager.react(messageId, request.emoji());
    }

    @PlatformMutation("Remove a reaction")
    @RestPath("/messages/{messageId}/reactions/{emoji}")
    @RolesAllowed({DevtownRoles.ENGINEER, DevtownRoles.SERVICE, DevtownRoles.ADMIN})
    public void unreact(@PathParam Long messageId, @PathParam String emoji) {
        reactionManager.unreact(messageId, emoji);
    }

    public record SendMessageRequest(String sender, String content) {}
    public record JoinChannelRequest(String memberId) {}
    public record ReactionRequest(String emoji) {}
}
