package io.casehub.devtown.app.api;

import io.casehub.devtown.app.mcp.CaseInfo;
import io.casehub.devtown.app.mcp.PrReviewCaseTracker;
import io.casehub.devtown.github.GitHubRepoApi;
import io.casehub.devtown.review.PrDiff;
import io.casehub.devtown.review.PrDiffCache;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Path("/api/devtown/reviews/{caseId}/diff")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@io.casehub.platform.api.mcp.HandWrittenEndpoint("PR file diff — file list and before/after content")
public class DiffResource {

    private static final Logger LOG = Logger.getLogger(DiffResource.class);

    @Inject PrReviewCaseTracker caseTracker;
    @Inject PrDiffCache diffCache;
    @Inject @RestClient GitHubRepoApi repoApi;

    private final ConcurrentHashMap<String, Optional<String>> contentCache = new ConcurrentHashMap<>();

    public record FileListEntry(String path, String status, int additions, int deletions) {}

    public record FileDiffResponse(
            String path, String status,
            String before, String after,
            String patch,
            int additions, int deletions
    ) {}

    @GET
    public List<FileListEntry> listFiles(@PathParam("caseId") String caseId) {
        var caseInfo = resolveCase(caseId);
        PrDiff diff = resolveDiff(caseInfo);
        return diff.files().stream()
                .map(f -> new FileListEntry(f.path(), f.status(), f.additions(), f.deletions()))
                .toList();
    }

    @GET
    @Path("/{filePath: .+}")
    public FileDiffResponse getFileDiff(
            @PathParam("caseId") String caseId,
            @PathParam("filePath") String filePath) {
        var caseInfo = resolveCase(caseId);
        PrDiff diff = resolveDiff(caseInfo);

        var file = diff.files().stream()
                .filter(f -> f.path().equals(filePath))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("File not found in diff: " + filePath));

        String[] parts = diff.repo().split("/", 2);
        String owner = parts[0];
        String repo = parts[1];

        String baseRef = caseInfo.payload().baseRef();
        String headRef = caseInfo.payload().headSha();

        String before = null;
        String after = null;

        if (!"added".equals(file.status()) && baseRef != null) {
            before = fetchContent(owner, repo, filePath, baseRef);
        }
        if (!"removed".equals(file.status()) && headRef != null) {
            after = fetchContent(owner, repo, filePath, headRef);
        }

        return new FileDiffResponse(
                file.path(), file.status(),
                before, after,
                file.patch(),
                file.additions(), file.deletions());
    }

    private CaseInfo resolveCase(String caseId) {
        var caseInfo = caseTracker.getCase(UUID.fromString(caseId));
        if (caseInfo == null) {
            throw new NotFoundException("Case not found: " + caseId);
        }
        return caseInfo;
    }

    private PrDiff resolveDiff(CaseInfo caseInfo) {
        return diffCache.get(
                caseInfo.payload().repo(),
                caseInfo.payload().prNumber(),
                caseInfo.payload().headSha());
    }

    private String fetchContent(String owner, String repo, String path, String ref) {
        String cacheKey = owner + "/" + repo + ":" + ref + ":" + path;
        return contentCache.computeIfAbsent(cacheKey, k -> {
            try {
                Map<String, Object> response = repoApi.getFileContent(owner, repo, path, ref);
                String encoding = (String) response.get("encoding");
                if (!"base64".equals(encoding)) {
                    return Optional.empty();
                }
                String content = (String) response.get("content");
                return Optional.of(new String(
                        Base64.getMimeDecoder().decode(content), StandardCharsets.UTF_8));
            } catch (Exception e) {
                LOG.debugf("Could not fetch content for %s/%s:%s@%s: %s",
                        owner, repo, path, ref, e.getMessage());
                return Optional.empty();
            }
        }).orElse(null);
    }
}
