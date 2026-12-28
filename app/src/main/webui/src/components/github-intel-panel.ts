import { LitElement, html, css } from "lit";
import { customElement, property } from "lit/decorators.js";

@customElement("devtown-github-intel-panel")
export class DevtownGithubIntelPanel extends LitElement {
  @property({ type: String }) actorId = "";
  @property({ type: String }) endpoint = "";
  @property({ type: Object }) data: any = null;

  static styles = css`
    :host { display: block; padding: var(--pages-spacing-md, 16px); }
    h3 { margin: 0 0 var(--pages-spacing-sm, 8px); font-size: 0.875rem; }
    .metrics { display: grid; grid-template-columns: 1fr 1fr; gap: var(--pages-spacing-sm, 8px); }
    .metric { padding: var(--pages-spacing-sm, 8px); background: var(--pages-color-surface-raised, #f5f5f5); border-radius: var(--pages-radius-sm, 4px); }
    .metric-label { font-size: 0.75rem; color: var(--pages-color-text-secondary, #666); }
    .metric-value { font-size: 1.25rem; font-weight: 600; }
  `;

  connectedCallback() {
    super.connectedCallback();
    this.addEventListener("contributor-selected", ((e: CustomEvent) => {
      this.actorId = e.detail.actorId;
      this._loadData();
    }) as EventListener);
  }

  private async _loadData() {
    if (!this.actorId || !this.endpoint) return;
    const res = await fetch(`${this.endpoint}/contributors/${this.actorId}`);
    if (res.ok) {
      this.data = await res.json();
      this.requestUpdate();
    }
  }

  render() {
    if (!this.data) return html`<p>Select a contributor</p>`;
    return html`
      <h3>GitHub Intelligence</h3>
      <div class="metrics">
        <div class="metric">
          <div class="metric-label">Global Score</div>
          <div class="metric-value">${this.data.globalScore != null ? (this.data.globalScore * 100).toFixed(0) + "%" : "—"}</div>
        </div>
        <div class="metric">
          <div class="metric-label">Recent Outcomes</div>
          <div class="metric-value">${this.data.recentOutcomes?.length ?? 0}</div>
        </div>
      </div>
    `;
  }
}
