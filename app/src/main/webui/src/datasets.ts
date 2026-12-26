import { bind, restSource } from "@casehubio/pages-ui";
import type { DataSetId } from "@casehubio/pages-data";
import type { WsTriggerEvent } from "@casehubio/pages-ui";
import { WsTriggerPool } from "@casehubio/pages-data/dist/datasource/sources/ws-trigger-pool.js";
import { createPushTriggerPool } from "./push-trigger-pool.js";

const pushPool = createPushTriggerPool(["governance:queue", "governance:commitments", "governance:sla", "reviews:*:status", "trust:*:score"]) as unknown as WsTriggerPool;
const pushTriggerUrl = "push://trigger";

function rest(id: string, url: string, opts?: {
  dataPath?: string;
  expression?: string;
  refreshTime?: string;
  triggerUrl?: string;
  triggerPool?: WsTriggerPool;
  triggerFilter?: (event: WsTriggerEvent) => boolean;
}) {
  const binding = bind(id, restSource(url, id as DataSetId, opts));
  return opts?.refreshTime ? { ...binding, refreshTime: opts.refreshTime } : binding;
}

export function createDatasets(prefs: Record<string, string>) {
  const opRefresh = prefs["refresh.operational"] ?? undefined;
  const metRefresh = prefs["refresh.metrics"] ?? undefined;
  const caseRefresh = prefs["refresh.caseDetail"] ?? "30second";

  return [
    rest("queue-status", "/api/devtown/governance/queue-status", {
      dataPath: "reviews",
      refreshTime: opRefresh,
      triggerUrl: pushTriggerUrl,
      triggerPool: pushPool,
      triggerFilter: (e: WsTriggerEvent) =>
        e.topic === "governance:queue" || (e.topic.startsWith("reviews:") && e.topic.endsWith(":status")),
    }),
    rest("problems", "/api/devtown/governance/problems?threshold_minutes=0", { dataPath: "items", refreshTime: opRefresh }),
    rest("merge-queue", "/api/devtown/governance/merge-queue", { dataPath: "queuedPrs", refreshTime: opRefresh }),
    rest("active-batches", "/api/devtown/governance/merge-queue", { dataPath: "activeBatches", refreshTime: opRefresh }),
    rest("triage", "/api/devtown/governance/triage", { dataPath: "items", refreshTime: opRefresh }),

    rest("system-health", "/api/devtown/governance/system-health", { expression: "[$]", refreshTime: metRefresh }),
    rest("merge-queue-metrics", "/api/devtown/governance/merge-queue/metrics", { expression: "[$]", refreshTime: metRefresh }),
    rest("reviewers", "/api/devtown/reviews/reviewers", { dataPath: "items", refreshTime: metRefresh }),
    rest("contributors", "/api/devtown/reviews/contributors", { dataPath: "items", refreshTime: metRefresh }),
    rest("sla-comparison", "/api/devtown/governance/sla-comparison", { dataPath: "entries", refreshTime: metRefresh }),

    rest("recent-events", "/api/devtown/governance/recent-events?limit=100", { refreshTime: opRefresh }),

    rest("case-definitions", "/api/v1/case-definitions"),

    rest("plan-items", "/api/v1/cases/#{row.caseId}/plan-items", {
      refreshTime: caseRefresh,
      triggerUrl: pushTriggerUrl,
      triggerPool: pushPool,
      triggerFilter: (e: WsTriggerEvent) => e.topic === "governance:queue",
    }),
    rest("goal-status", "/api/v1/cases/#{row.caseId}/goals", {
      refreshTime: caseRefresh,
      triggerUrl: pushTriggerUrl,
      triggerPool: pushPool,
      triggerFilter: (e: WsTriggerEvent) =>
        e.topic === "governance:queue" || (e.topic.startsWith("reviews:") && e.topic.endsWith(":status")),
    }),
    rest("case-context", "/api/v1/cases/#{row.caseId}/context", {
      refreshTime: caseRefresh,
      triggerUrl: pushTriggerUrl,
      triggerPool: pushPool,
      triggerFilter: (e: WsTriggerEvent) =>
        e.topic.startsWith("reviews:") && e.topic.endsWith(":status"),
    }),
  ];
}
