package io.casehub.devtown.github;

import io.casehub.devtown.domain.BatchBranchClient;
import io.casehub.devtown.domain.BatchBranchOutcome;
import io.casehub.devtown.domain.BranchDeleteOutcome;
import io.casehub.devtown.domain.PrRef;
import io.casehub.platform.api.confirmation.ConfirmationRequiredException;
import io.casehub.platform.api.confirmation.ConfirmationResult;
import io.casehub.platform.api.confirmation.OperationConfirmationProvider;
import io.casehub.platform.api.confirmation.OperationDescriptor;
import io.casehub.platform.api.confirmation.RequiresConfirmation;
import io.casehub.platform.api.identity.CurrentPrincipal;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class GitHubBatchBranchClient implements BatchBranchClient {

    private final GitHubGitApi gitApi;
    private final OperationConfirmationProvider confirmationProvider;
    private final CurrentPrincipal currentPrincipal;

    public GitHubBatchBranchClient(@RestClient GitHubGitApi gitApi,
                                    OperationConfirmationProvider confirmationProvider,
                                    CurrentPrincipal currentPrincipal) {
        this.gitApi = gitApi;
        this.confirmationProvider = confirmationProvider;
        this.currentPrincipal = currentPrincipal;
    }

    @Override
    public BatchBranchOutcome createBatchBranch(
            String owner, String repo,
            String targetBranch, String batchId,
            List<PrRef> prs) {
        try {
            String baseSha = gitApi.getRef(owner, repo, "heads/" + targetBranch).sha();
            if (baseSha == null) {
                return new BatchBranchOutcome.Failure(
                    "target branch '" + targetBranch + "' has no resolvable SHA");
            }

            String branchName = "merge-queue/batch-" + batchId;
            try {
                gitApi.deleteRef(owner, repo, "heads/" + branchName);
            } catch (WebApplicationException ignored) {
            }

            gitApi.createRef(owner, repo,
                Map.of("ref", "refs/heads/" + branchName, "sha", baseSha));

            for (PrRef pr : prs) {
                try {
                    gitApi.merge(owner, repo,
                        Map.of("base", branchName, "head", pr.headSha(),
                               "commit_message", "Merge PR #" + pr.number() + " into " + branchName));
                } catch (WebApplicationException e) {
                    if (e.getResponse().getStatus() == 409) {
                        return new BatchBranchOutcome.MergeConflict(pr.number(), branchName);
                    }
                    return new BatchBranchOutcome.Failure(
                        "merge failed for PR #" + pr.number() + ": HTTP " + e.getResponse().getStatus());
                }
            }

            String tipSha = gitApi.getRef(owner, repo, "heads/" + branchName).sha();
            if (tipSha == null) {
                return new BatchBranchOutcome.Failure(
                    "batch branch '" + branchName + "' has no resolvable SHA after merges");
            }
            return new BatchBranchOutcome.Created(branchName, tipSha);

        } catch (WebApplicationException e) {
            return new BatchBranchOutcome.Failure("api error: HTTP " + e.getResponse().getStatus());
        } catch (Exception e) {
            return new BatchBranchOutcome.Failure("api error: " + e.getMessage());
        }
    }

    @Override
    @RequiresConfirmation(summary = "Delete branch in repository") // enforced programmatically below
    public BranchDeleteOutcome deleteBatchBranch(String owner, String repo, String branchName) {
        var descriptor = new OperationDescriptor(
                "Delete branch %s in %s/%s".formatted(branchName, owner, repo),
                Map.of("owner", owner, "repo", repo, "branchName", branchName));
        var confirmResult = confirmationProvider.confirm(
                currentPrincipal.actorId(), currentPrincipal.tenancyId(), descriptor);
        if (confirmResult != ConfirmationResult.CONFIRMED) {
            throw new ConfirmationRequiredException(descriptor, confirmResult);
        }
        try {
            gitApi.deleteRef(owner, repo, "heads/" + branchName);
            return new BranchDeleteOutcome.Deleted(branchName);
        } catch (WebApplicationException e) {
            if (e.getResponse().getStatus() == 422) {
                return new BranchDeleteOutcome.NotFound(branchName);
            }
            return new BranchDeleteOutcome.Failure("delete failed: HTTP " + e.getResponse().getStatus());
        } catch (Exception e) {
            return new BranchDeleteOutcome.Failure("delete failed: " + e.getMessage());
        }
    }
}
