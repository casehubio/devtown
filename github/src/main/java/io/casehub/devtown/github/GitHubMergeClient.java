package io.casehub.devtown.github;

import io.casehub.devtown.domain.MergeClient;
import io.casehub.devtown.domain.MergeOutcome;
import io.casehub.platform.api.confirmation.ConfirmationRequiredException;
import io.casehub.platform.api.confirmation.ConfirmationResult;
import io.casehub.platform.api.confirmation.OperationConfirmationProvider;
import io.casehub.platform.api.confirmation.OperationDescriptor;
import io.casehub.platform.api.confirmation.RequiresConfirmation;
import io.casehub.platform.api.identity.CurrentPrincipal;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import java.util.Map;

@ApplicationScoped
public class GitHubMergeClient implements MergeClient {

    private final GitHubMergeApi api;
    private final String mergeMethod;
    private final OperationConfirmationProvider confirmationProvider;
    private final CurrentPrincipal currentPrincipal;

    public GitHubMergeClient(@RestClient GitHubMergeApi api,
                              @ConfigProperty(name = "devtown.github.merge-method", defaultValue = "squash") String mergeMethod,
                              OperationConfirmationProvider confirmationProvider,
                              CurrentPrincipal currentPrincipal) {
        this.api = api;
        this.mergeMethod = mergeMethod;
        this.confirmationProvider = confirmationProvider;
        this.currentPrincipal = currentPrincipal;
    }

    @Override
    @RequiresConfirmation(summary = "Merge PR to protected branch") // enforced programmatically below
    public MergeOutcome merge(String owner, String repo, int prNumber, String headSha) {
        var descriptor = new OperationDescriptor(
                "Merge PR #%d to %s/%s".formatted(prNumber, owner, repo),
                Map.of("owner", owner, "repo", repo, "prNumber", String.valueOf(prNumber)));
        var confirmResult = confirmationProvider.confirm(
                currentPrincipal.actorId(), currentPrincipal.tenancyId(), descriptor);
        if (confirmResult != ConfirmationResult.CONFIRMED) {
            throw new ConfirmationRequiredException(descriptor, confirmResult);
        }
        try {
            var body = Map.<String, Object>of(
                "merge_method", mergeMethod,
                "sha", headSha
            );
            var response = api.merge(owner, repo, prNumber, body);
            String mergeSha = (String) response.get("sha");
            return new MergeOutcome.Success(mergeSha);
        } catch (WebApplicationException e) {
            int status = e.getResponse().getStatus();
            return switch (status) {
                case 409 -> new MergeOutcome.Failure("merge conflict or SHA mismatch");
                case 405 -> new MergeOutcome.Failure("branch protection prevents merge");
                case 422 -> new MergeOutcome.Failure("PR not mergeable");
                default -> new MergeOutcome.Failure("api error: HTTP " + status);
            };
        } catch (Exception e) {
            return new MergeOutcome.Failure("api error: " + e.getMessage());
        }
    }
}
