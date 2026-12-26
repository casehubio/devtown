package io.casehub.devtown.github;

import io.casehub.platform.api.authn.ServiceAccessToken;
import io.casehub.platform.api.authn.ServiceConnection;
import io.casehub.platform.api.authn.ServiceConnectionProvider;
import io.casehub.platform.api.authn.ServiceConnectionStatus;
import io.casehub.platform.api.identity.CurrentPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GitHubTokenProviderProducerTest {

    private static final InstallationTokenClient DUMMY_CLIENT = (id, jwt) -> null;

    private static ServiceConnectionProvider disconnectedProvider() {
        var provider = mock(ServiceConnectionProvider.class);
        when(provider.getConnection(anyString(), anyString(), anyString()))
                .thenReturn(new ServiceConnection("actor", "github", "tenant",
                        ServiceConnectionStatus.DISCONNECTED, Set.of(), Set.of(), null, "default", true, null));
        return provider;
    }

    private static CurrentPrincipal stubPrincipal() {
        return new CurrentPrincipal() {
            @Override public String actorId() { return "test-actor"; }
            @Override public Set<String> groups() { return Set.of(); }
            @Override public String tenancyId() { return "test-tenant"; }
            @Override public boolean isCrossTenantAdmin() { return false; }
        };
    }

    @Test
    void fallsBackToPatWhenNoAppConfig() {
        var producer = new GitHubTokenProviderProducer();

        GitHubTokenProvider provider = producer.tokenProvider(
            Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.of("ghp_mytoken"), DUMMY_CLIENT,
            disconnectedProvider(), stubPrincipal());

        assertThat(provider.getToken()).isEqualTo("ghp_mytoken");
    }

    @Test
    void fallsBackToEmptyPatWhenNothingConfigured() {
        var producer = new GitHubTokenProviderProducer();

        GitHubTokenProvider provider = producer.tokenProvider(
            Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty(), DUMMY_CLIENT,
            disconnectedProvider(), stubPrincipal());

        assertThat(provider.getToken()).isEmpty();
    }

    @Test
    void treatsEmptyStringsAsAbsent() {
        var producer = new GitHubTokenProviderProducer();

        GitHubTokenProvider provider = producer.tokenProvider(
            Optional.of(""), Optional.of(""), Optional.of(""),
            Optional.of("ghp_pat"), DUMMY_CLIENT,
            disconnectedProvider(), stubPrincipal());

        assertThat(provider.getToken()).isEqualTo("ghp_pat");
    }

    @Test
    void fallsBackToAppProviderWhenAllAppConfigPresent(@TempDir Path tempDir) throws Exception {
        var gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        var keyPair = gen.generateKeyPair();
        Path pemFile = tempDir.resolve("key.pem");
        byte[] encoded = keyPair.getPrivate().getEncoded();
        String base64 = java.util.Base64.getMimeEncoder(64, "\n".getBytes())
            .encodeToString(encoded);
        Files.writeString(pemFile,
            "-----BEGIN PRIVATE KEY-----\n" + base64 + "\n-----END PRIVATE KEY-----\n");

        InstallationTokenClient mockClient = (id, jwt) ->
            new InstallationToken("ghs_test", Instant.now().plusSeconds(3600));

        var producer = new GitHubTokenProviderProducer();
        GitHubTokenProvider provider = producer.tokenProvider(
            Optional.of("12345"), Optional.of(pemFile.toString()),
            Optional.of("67890"), Optional.of(""), mockClient,
            disconnectedProvider(), stubPrincipal());

        assertThat(provider.getToken()).isEqualTo("ghs_test");
    }

    @Test
    void oauthTakesPriorityOverFallback() {
        var connectionProvider = mock(ServiceConnectionProvider.class);
        when(connectionProvider.getConnection(anyString(), anyString(), anyString()))
                .thenReturn(new ServiceConnection("actor", "github", "tenant",
                        ServiceConnectionStatus.CONNECTED, Set.of("repo"), Set.of(),
                        Instant.now(), "default", true, null));
        when(connectionProvider.getAccessToken(anyString(), anyString(), anyString()))
                .thenReturn(new ServiceAccessToken("oauth-token", Instant.now().plusSeconds(3600), Set.of("repo")));

        var producer = new GitHubTokenProviderProducer();
        GitHubTokenProvider provider = producer.tokenProvider(
            Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.of("ghp_pat_fallback"), DUMMY_CLIENT,
            connectionProvider, stubPrincipal());

        assertThat(provider.getToken()).isEqualTo("oauth-token");
    }

    @Test
    void throwsOnPartialAppConfig() {
        var producer = new GitHubTokenProviderProducer();

        assertThatThrownBy(() -> producer.tokenProvider(
            Optional.of("12345"), Optional.empty(), Optional.empty(),
            Optional.empty(), DUMMY_CLIENT,
            disconnectedProvider(), stubPrincipal()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Partial GitHub App config");
    }

    @Test
    void throwsOnPartialAppConfigMissingKeyPath() {
        var producer = new GitHubTokenProviderProducer();

        assertThatThrownBy(() -> producer.tokenProvider(
            Optional.of("12345"), Optional.empty(), Optional.of("67890"),
            Optional.empty(), DUMMY_CLIENT,
            disconnectedProvider(), stubPrincipal()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Partial GitHub App config");
    }
}
