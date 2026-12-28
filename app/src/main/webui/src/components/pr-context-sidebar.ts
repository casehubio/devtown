import { LitElement, html, css } from "lit";
import { customElement, property } from "lit/decorators.js";

@customElement("devtown-pr-context-sidebar")
export class DevtownPrContextSidebar extends LitElement {
  @property({ type: Object }) channel: any;

  static styles = css`
    :host { display: block; padding: var(--pages-spacing-md, 16px); }
    .stat-row { display: flex; justify-content: space-between; padding: var(--pages-spacing-xs, 4px) 0; }
    .label { color: var(--pages-color-text-secondary, #666); font-size: 0.85rem; }
    .value { font-weight: 500; }
    .status-badge {
      display: inline-block; padding: 2px 8px;
      border-radius: var(--pages-radius-sm, 4px);
      font-size: 0.7rem; text-transform: uppercase; font-weight: 600;
    }
    .active { background: var(--pages-color-success-subtle, #e8f5e9); color: var(--pages-color-success, #2e7d32); }
    .archived { background: var(--pages-color-text-secondary-subtle, #f5f5f5); color: var(--pages-color-text-secondary, #666); }
    h4 { margin: 0 0 var(--pages-spacing-sm, 8px); font-size: 0.9rem; }
  `;

  connectedCallback() {
    super.connectedCallback();
    this.addEventListener("channel-selected", ((e: CustomEvent) => {
      this.channel = e.detail;
    }) as EventListener);
  }

  render() {
    if (!this.channel) return html`<p>Select a channel to see PR context</p>`;
    const ch = this.channel;
    const paused = ch.paused ?? false;
    return html`
      <h4>PR Context</h4>
      <div class="stat-row">
        <span class="label">Status</span>
        <span class="status-badge ${paused ? "archived" : "active"}">${paused ? "Archived" : "Active"}</span>
      </div>
      <div class="stat-row">
        <span class="label">Channel</span>
        <span class="value">${ch.name ?? "—"}</span>
      </div>
      <div class="stat-row">
        <span class="label">Type</span>
        <span class="value">${ch.semantic ?? "—"}</span>
      </div>
      <div class="stat-row">
        <span class="label">Last Activity</span>
        <span class="value">${this._formatTime(ch.lastActivityAt)}</span>
      </div>
    `;
  }

  private _formatTime(iso: string): string {
    if (!iso) return "—";
    const d = new Date(iso);
    const now = Date.now();
    const diffMs = now - d.getTime();
    const diffMin = Math.floor(diffMs / 60000);
    if (diffMin < 60) return `${diffMin}m ago`;
    const diffHr = Math.floor(diffMin / 60);
    if (diffHr < 24) return `${diffHr}h ago`;
    return `${Math.floor(diffHr / 24)}d ago`;
  }
}
