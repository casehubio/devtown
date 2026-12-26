package io.casehub.devtown.app;

import io.casehub.agency.deliberation.judgment.protocol.MajorityJudgmentAgreement;
import io.casehub.agency.deliberation.judgment.protocol.ThresholdJudgmentAgreement;
import io.casehub.agency.deliberation.judgment.protocol.UnanimousJudgmentAgreement;
import io.casehub.devtown.review.approval.ApprovalGateConfig;
import io.casehub.devtown.review.approval.ApprovalGateConfig.RiskLevel;
import io.casehub.work.api.WorkItem;
import io.casehub.work.api.WorkItemStatus;
import io.casehub.work.api.spi.WorkItemStore;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

@Path("/api/devtown/reviews/{caseId}/approval-gate")
@Produces(MediaType.APPLICATION_JSON)
@io.casehub.platform.api.mcp.HandWrittenEndpoint("approval gate quorum status for a review case")
public class ApprovalGateResource {

    private static final List<WorkItemStatus> ALL_STATUSES = List.of(
        WorkItemStatus.PENDING, WorkItemStatus.ASSIGNED, WorkItemStatus.IN_PROGRESS,
        WorkItemStatus.COMPLETED, WorkItemStatus.REJECTED, WorkItemStatus.CANCELLED);

    @Inject
    WorkItemStore workItemStore;

    public record ApprovalGateResponse(
        String caseId,
        QuorumPolicy quorumPolicy,
        List<Voter> voters,
        String outcome
    ) {}

    public record QuorumPolicy(int requiredReviewers, int minApprovals, String type) {}
    public record Voter(String actorId, String decision) {}

    @GET
    public ApprovalGateResponse getApprovalGate(@PathParam("caseId") String caseId) {
        var id = UUID.fromString(caseId);
        var items = workItemStore.findByParentIdWithStatuses(id, ALL_STATUSES);

        var gateItems = items.stream()
            .filter(wi -> wi.types() != null && wi.types().contains("human-decision"))
            .toList();

        var policy = policyFor(RiskLevel.MEDIUM);

        if (gateItems.isEmpty()) {
            return new ApprovalGateResponse(caseId, policy, List.of(), "NOT_REQUIRED");
        }

        var voters = gateItems.stream()
            .map(ApprovalGateResource::toVoter)
            .toList();

        return new ApprovalGateResponse(caseId, policy, voters, resolveOutcome(gateItems));
    }

    private static Voter toVoter(WorkItem wi) {
        String actorId = wi.assigneeId() != null ? wi.assigneeId() : "unassigned";
        String decision = switch (wi.status()) {
            case COMPLETED -> "APPROVED";
            case REJECTED, CANCELLED -> "REJECTED";
            default -> "PENDING";
        };
        return new Voter(actorId, decision);
    }

    private static String resolveOutcome(List<WorkItem> items) {
        boolean anyCompleted = items.stream()
            .anyMatch(wi -> wi.status() == WorkItemStatus.COMPLETED);
        boolean anyRejected = items.stream()
            .anyMatch(wi -> wi.status() == WorkItemStatus.REJECTED
                || wi.status() == WorkItemStatus.CANCELLED);
        if (anyRejected) return "REJECTED";
        if (anyCompleted) return "APPROVED";
        return "IN_PROGRESS";
    }

    static QuorumPolicy policyFor(RiskLevel risk) {
        var policy = ApprovalGateConfig.policyForRisk(risk);
        int reviewers = ApprovalGateConfig.reviewerCountForRisk(risk);
        String type;
        int minApprovals;
        if (policy instanceof ThresholdJudgmentAgreement t) {
            type = "THRESHOLD";
            minApprovals = t.minApprovals();
        } else if (policy instanceof MajorityJudgmentAgreement) {
            type = "MAJORITY";
            minApprovals = (reviewers / 2) + 1;
        } else if (policy instanceof UnanimousJudgmentAgreement) {
            type = "UNANIMOUS";
            minApprovals = reviewers;
        } else {
            type = "UNKNOWN";
            minApprovals = 1;
        }
        return new QuorumPolicy(reviewers, minApprovals, type);
    }
}
