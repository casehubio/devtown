package io.casehub.devtown.app.github;

import io.casehub.platform.api.authn.AuthenticationEventListener;
import io.casehub.platform.api.authn.OAuthTokenStore;
import io.casehub.platform.api.authn.ScopeRegistry;
import io.casehub.platform.api.authn.ServiceConnectionProvider;
import io.casehub.platform.authn.social.OAuthTokenManagerCore;
import io.casehub.platform.authn.social.ServiceConnectionProviderCore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

import java.util.Set;

@ApplicationScoped
public class DevtownOAuthBeans {

    private static final Set<String> GITHUB_SCOPES = Set.of("repo", "read:user");

    @Produces
    @ApplicationScoped
    public OAuthTokenManagerCore oAuthTokenManagerCore(OAuthTokenStore tokenStore) {
        AuthenticationEventListener noOpListener = new AuthenticationEventListener() {};
        return new OAuthTokenManagerCore(tokenStore, (provider, refreshToken) -> null, noOpListener);
    }

    @Produces
    @ApplicationScoped
    public ServiceConnectionProvider serviceConnectionProvider(
            OAuthTokenStore tokenStore,
            OAuthTokenManagerCore tokenManager) {
        ScopeRegistry scopeRegistry = new ScopeRegistry() {
            @Override public void register(String provider, Set<String> scopes, Class<?> consumer) {}
            @Override public Set<String> requiredScopes(String provider) {
                return "github".equals(provider) ? GITHUB_SCOPES : Set.of();
            }
            @Override public Set<String> requiredScopes(String provider, Class<?> consumer) {
                return requiredScopes(provider);
            }
            @Override public boolean satisfies(String provider, Set<String> grantedScopes) {
                return grantedScopes.containsAll(requiredScopes(provider));
            }
            @Override public Set<String> missingScopes(String provider, Set<String> grantedScopes) {
                var missing = new java.util.HashSet<>(requiredScopes(provider));
                missing.removeAll(grantedScopes);
                return Set.copyOf(missing);
            }
            @Override public Set<String> registeredProviders() {
                return Set.of("github");
            }
        };
        return new ServiceConnectionProviderCore(tokenStore, tokenManager, scopeRegistry);
    }
}
