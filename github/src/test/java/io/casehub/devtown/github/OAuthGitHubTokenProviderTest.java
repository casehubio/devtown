package io.casehub.devtown.github;

import io.casehub.platform.api.authn.ServiceAccessToken;
import io.casehub.platform.api.authn.ServiceConnection;
import io.casehub.platform.api.authn.ServiceConnectionProvider;
import io.casehub.platform.api.authn.ServiceConnectionStatus;
import io.casehub.platform.api.identity.CurrentPrincipal;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OAuthGitHubTokenProviderTest {

    @Test
    void getToken_returnsOAuthTokenWhenConnected() {
        var connectionProvider = mock(ServiceConnectionProvider.class);
        var principal = stubPrincipal("actor-1", "tenant-1");

        when(connectionProvider.getConnection("actor-1", "github", "tenant-1"))
                .thenReturn(connection(ServiceConnectionStatus.CONNECTED));
        when(connectionProvider.getAccessToken("actor-1", "github", "tenant-1"))
                .thenReturn(new ServiceAccessToken("oauth-token-123", Instant.now().plusSeconds(3600), Set.of("repo")));

        var provider = new OAuthGitHubTokenProvider(connectionProvider, principal);
        assertThat(provider.getToken()).isEqualTo("oauth-token-123");
    }

    @Test
    void getToken_returnsNullWhenDisconnected() {
        var connectionProvider = mock(ServiceConnectionProvider.class);
        var principal = stubPrincipal("actor-1", "tenant-1");

        when(connectionProvider.getConnection("actor-1", "github", "tenant-1"))
                .thenReturn(connection(ServiceConnectionStatus.DISCONNECTED));

        var provider = new OAuthGitHubTokenProvider(connectionProvider, principal);
        assertThat(provider.getToken()).isNull();
    }

    @Test
    void getToken_returnsNullWhenPartialScope() {
        var connectionProvider = mock(ServiceConnectionProvider.class);
        var principal = stubPrincipal("actor-1", "tenant-1");

        when(connectionProvider.getConnection("actor-1", "github", "tenant-1"))
                .thenReturn(connection(ServiceConnectionStatus.PARTIAL));

        var provider = new OAuthGitHubTokenProvider(connectionProvider, principal);
        assertThat(provider.getToken()).isNull();
    }

    @Test
    void getToken_returnsNullOnException() {
        var connectionProvider = mock(ServiceConnectionProvider.class);
        var principal = stubPrincipal("actor-1", "tenant-1");

        when(connectionProvider.getConnection("actor-1", "github", "tenant-1"))
                .thenThrow(new RuntimeException("store unavailable"));

        var provider = new OAuthGitHubTokenProvider(connectionProvider, principal);
        assertThat(provider.getToken()).isNull();
    }

    private static ServiceConnection connection(ServiceConnectionStatus status) {
        return new ServiceConnection("actor-1", "github", "tenant-1",
                status, Set.of("repo"), Set.of(), Instant.now(), "default", true, null);
    }

    private static CurrentPrincipal stubPrincipal(String actorId, String tenancyId) {
        return new CurrentPrincipal() {
            @Override public String actorId() { return actorId; }
            @Override public Set<String> groups() { return Set.of(); }
            @Override public String tenancyId() { return tenancyId; }
            @Override public boolean isCrossTenantAdmin() { return false; }
        };
    }
}
