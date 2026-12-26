package io.casehub.devtown.github;

import io.casehub.platform.api.authn.ServiceConnectionProvider;
import io.casehub.platform.api.authn.ServiceConnectionStatus;
import io.casehub.platform.api.identity.CurrentPrincipal;
import org.jboss.logging.Logger;

public class OAuthGitHubTokenProvider implements GitHubTokenProvider {

    private static final Logger LOG = Logger.getLogger(OAuthGitHubTokenProvider.class);

    private final ServiceConnectionProvider connectionProvider;
    private final CurrentPrincipal currentPrincipal;

    public OAuthGitHubTokenProvider(ServiceConnectionProvider connectionProvider,
                                     CurrentPrincipal currentPrincipal) {
        this.connectionProvider = connectionProvider;
        this.currentPrincipal = currentPrincipal;
    }

    @Override
    public String getToken() {
        try {
            var connection = connectionProvider.getConnection(
                    currentPrincipal.actorId(), "github", currentPrincipal.tenancyId());
            if (connection.status() != ServiceConnectionStatus.CONNECTED) {
                return null;
            }
            var accessToken = connectionProvider.getAccessToken(
                    currentPrincipal.actorId(), "github", currentPrincipal.tenancyId());
            return accessToken.accessToken();
        } catch (Exception e) {
            LOG.debugf("OAuth token unavailable for actor %s: %s",
                    currentPrincipal.actorId(), e.getMessage());
            return null;
        }
    }
}
