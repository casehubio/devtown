package io.casehub.devtown.app.api;

import io.casehub.devtown.app.mcp.CaseInfo;
import io.casehub.devtown.app.mcp.CaseTrackingStatus;
import io.casehub.devtown.app.mcp.PrReviewCaseTracker;
import io.casehub.devtown.github.GitHubRepoApi;
import io.casehub.devtown.review.PrDiff;
import io.casehub.devtown.review.PrDiffCache;
import io.casehub.devtown.review.PrPayload;
import jakarta.ws.rs.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DiffResourceTest {

    private DiffResource resource;
    private PrReviewCaseTracker caseTracker;
    private PrDiffCache diffCache;
    private GitHubRepoApi repoApi;

    private static final UUID CASE_ID = UUID.randomUUID();
    private static final String REPO = "acme/widget";
    private static final int PR_NUMBER = 42;
    private static final String HEAD_SHA = "abc123";
    private static final String BASE_REF = "main";

    @BeforeEach
    void setUp() {
        caseTracker = mock(PrReviewCaseTracker.class);
        diffCache = mock(PrDiffCache.class);
        repoApi = mock(GitHubRepoApi.class);

        resource = new DiffResource();
        resource.caseTracker = caseTracker;
        resource.diffCache = diffCache;
        resource.repoApi = repoApi;

        var payload = new PrPayload(REPO, PR_NUMBER, HEAD_SHA, BASE_REF, 150,
                "dev-user", 1001L, List.of("src/Main.java", "README.md"));
        var caseInfo = new CaseInfo(CASE_ID, "tenant-1", payload,
                Instant.now(), Instant.now(), CaseTrackingStatus.RUNNING);
        when(caseTracker.getCase(CASE_ID)).thenReturn(caseInfo);
    }

    @Test
    void listFiles_returnsFileList() {
        var diff = new PrDiff(REPO, PR_NUMBER, null, null, List.of(
                new PrDiff.FileDiff("src/Main.java", "modified", "@@ -1 +1 @@\n-old\n+new", 1, 1),
                new PrDiff.FileDiff("README.md", "added", "@@ -0,0 +1 @@\n+hello", 1, 0)
        ), false);
        when(diffCache.get(REPO, PR_NUMBER, HEAD_SHA)).thenReturn(diff);

        var files = resource.listFiles(CASE_ID.toString());

        assertThat(files).hasSize(2);
        assertThat(files.get(0).path()).isEqualTo("src/Main.java");
        assertThat(files.get(0).status()).isEqualTo("modified");
        assertThat(files.get(0).additions()).isEqualTo(1);
        assertThat(files.get(1).path()).isEqualTo("README.md");
        assertThat(files.get(1).status()).isEqualTo("added");
    }

    @Test
    void getFileDiff_returnsBeforeAfterContent() {
        var diff = new PrDiff(REPO, PR_NUMBER, null, null, List.of(
                new PrDiff.FileDiff("src/Main.java", "modified", "@@ patch @@", 3, 1)
        ), false);
        when(diffCache.get(REPO, PR_NUMBER, HEAD_SHA)).thenReturn(diff);

        String beforeContent = "public class Main { }";
        String afterContent = "public class Main {\n    void run() {}\n}";
        when(repoApi.getFileContent("acme", "widget", "src/Main.java", BASE_REF))
                .thenReturn(base64ContentMap(beforeContent));
        when(repoApi.getFileContent("acme", "widget", "src/Main.java", HEAD_SHA))
                .thenReturn(base64ContentMap(afterContent));

        var response = resource.getFileDiff(CASE_ID.toString(), "src/Main.java");

        assertThat(response.path()).isEqualTo("src/Main.java");
        assertThat(response.status()).isEqualTo("modified");
        assertThat(response.before()).isEqualTo(beforeContent);
        assertThat(response.after()).isEqualTo(afterContent);
        assertThat(response.patch()).isEqualTo("@@ patch @@");
        assertThat(response.additions()).isEqualTo(3);
        assertThat(response.deletions()).isEqualTo(1);
    }

    @Test
    void getFileDiff_addedFile_hasNoBeforeContent() {
        var diff = new PrDiff(REPO, PR_NUMBER, null, null, List.of(
                new PrDiff.FileDiff("NewFile.java", "added", "@@ +1 @@\n+code", 1, 0)
        ), false);
        when(diffCache.get(REPO, PR_NUMBER, HEAD_SHA)).thenReturn(diff);

        String afterContent = "public class NewFile {}";
        when(repoApi.getFileContent("acme", "widget", "NewFile.java", HEAD_SHA))
                .thenReturn(base64ContentMap(afterContent));

        var response = resource.getFileDiff(CASE_ID.toString(), "NewFile.java");

        assertThat(response.before()).isNull();
        assertThat(response.after()).isEqualTo(afterContent);
        assertThat(response.status()).isEqualTo("added");
    }

    @Test
    void getFileDiff_removedFile_hasNoAfterContent() {
        var diff = new PrDiff(REPO, PR_NUMBER, null, null, List.of(
                new PrDiff.FileDiff("OldFile.java", "removed", "@@ -1 @@\n-code", 0, 1)
        ), false);
        when(diffCache.get(REPO, PR_NUMBER, HEAD_SHA)).thenReturn(diff);

        String beforeContent = "public class OldFile {}";
        when(repoApi.getFileContent("acme", "widget", "OldFile.java", BASE_REF))
                .thenReturn(base64ContentMap(beforeContent));

        var response = resource.getFileDiff(CASE_ID.toString(), "OldFile.java");

        assertThat(response.before()).isEqualTo(beforeContent);
        assertThat(response.after()).isNull();
        assertThat(response.status()).isEqualTo("removed");
    }

    @Test
    void getFileDiff_contentFetchFailure_returnsNullContent() {
        var diff = new PrDiff(REPO, PR_NUMBER, null, null, List.of(
                new PrDiff.FileDiff("src/Main.java", "modified", "@@ patch @@", 1, 1)
        ), false);
        when(diffCache.get(REPO, PR_NUMBER, HEAD_SHA)).thenReturn(diff);
        when(repoApi.getFileContent("acme", "widget", "src/Main.java", BASE_REF))
                .thenThrow(new RuntimeException("GitHub unavailable"));
        when(repoApi.getFileContent("acme", "widget", "src/Main.java", HEAD_SHA))
                .thenThrow(new RuntimeException("GitHub unavailable"));

        var response = resource.getFileDiff(CASE_ID.toString(), "src/Main.java");

        assertThat(response.before()).isNull();
        assertThat(response.after()).isNull();
        assertThat(response.patch()).isEqualTo("@@ patch @@");
    }

    @Test
    void getFileDiff_unknownFile_throws404() {
        var diff = new PrDiff(REPO, PR_NUMBER, null, null, List.of(
                new PrDiff.FileDiff("src/Main.java", "modified", "@@@@", 1, 0)
        ), false);
        when(diffCache.get(REPO, PR_NUMBER, HEAD_SHA)).thenReturn(diff);

        assertThatThrownBy(() -> resource.getFileDiff(CASE_ID.toString(), "nonexistent.java"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getFileDiff_unknownCase_throws404() {
        var unknownId = UUID.randomUUID();
        when(caseTracker.getCase(unknownId)).thenReturn(null);

        assertThatThrownBy(() -> resource.getFileDiff(unknownId.toString(), "any.java"))
                .isInstanceOf(NotFoundException.class);
    }

    private static Map<String, Object> base64ContentMap(String content) {
        String encoded = Base64.getMimeEncoder().encodeToString(content.getBytes());
        return Map.of("content", encoded, "encoding", "base64");
    }
}
