import type { WsTriggerEvent } from "@casehubio/pages-data/dist/datasource/sources/ws-trigger-pool.js";

type Handler = (event: WsTriggerEvent) => void;

const BACKOFF_BASE_MS = 1_000;
const MAX_BACKOFF_MS = 30_000;

export function createPushTriggerPool(topics: string[]) {
  const handlers = new Set<Handler>();
  let ws: WebSocket | null = null;
  let reconnectTimer: ReturnType<typeof setTimeout> | null = null;
  let reconnectAttempt = 0;
  let isReconnect = false;

  function connect(): void {
    if (ws && ws.readyState !== WebSocket.CLOSING && ws.readyState !== WebSocket.CLOSED) return;

    const wsProto = location.protocol === "https:" ? "wss:" : "ws:";
    ws = new WebSocket(`${wsProto}//${location.host}/ws/push`);

    ws.onopen = () => {
      reconnectAttempt = 0;
      ws!.send(JSON.stringify({ op: "listen", id: "trigger-pool", topics }));
      if (isReconnect) {
        const ev: WsTriggerEvent = { op: "reconnect", topic: "__reconnect__", payload: {} };
        for (const h of handlers) h(ev);
      }
      isReconnect = true;
    };

    ws.onmessage = (e: MessageEvent) => {
      try {
        const msg = JSON.parse(e.data as string) as WsTriggerEvent;
        if (msg.op === "event") {
          for (const h of handlers) h(msg);
        }
      } catch { /* skip non-JSON */ }
    };

    ws.onerror = () => { /* onclose fires after */ };

    ws.onclose = () => {
      if (handlers.size > 0) {
        const delay = Math.min(BACKOFF_BASE_MS * Math.pow(2, reconnectAttempt), MAX_BACKOFF_MS);
        reconnectAttempt++;
        reconnectTimer = setTimeout(connect, delay);
      }
    };
  }

  return {
    subscribe(_url: string, handler: Handler): void {
      handlers.add(handler);
      if (handlers.size === 1) connect();
    },
    unsubscribe(_url: string, handler: Handler): void {
      handlers.delete(handler);
      if (handlers.size === 0) {
        if (reconnectTimer) { clearTimeout(reconnectTimer); reconnectTimer = null; }
        if (ws) { ws.onclose = null; ws.close(); ws = null; }
      }
    },
    disconnectAll(): void {
      if (reconnectTimer) { clearTimeout(reconnectTimer); reconnectTimer = null; }
      if (ws) { ws.onclose = null; ws.close(); ws = null; }
      handlers.clear();
    },
  };
}
