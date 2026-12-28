import { LitElement, html, css } from "lit";
import { customElement, property } from "lit/decorators.js";

@customElement("devtown-precedent-detail")
export class DevtownPrecedentDetail extends LitElement {
  @property({ type: Object }) precedent: any;

  static styles = css`
    :host { display: block; padding: var(--pages-spacing-md, 16px); }
    .detail-row { display: flex; justify-content: space-between; padding: var(--pages-spacing-xs, 4px) 0; }
    .label { color: var(--pages-color-text-secondary, #666); }
  `;

  connectedCallback() {
    super.connectedCallback();
    this.addEventListener("precedent-selected", ((e: CustomEvent) => {
      this.precedent = e.detail;
    }) as EventListener);
  }

  render() {
    if (!this.precedent) return html`<p>Select a case to see details</p>`;
    return html`
      <div class="detail-row">
        <span class="label">Case</span>
        <span>${this.precedent.caseId}</span>
      </div>
      <div class="detail-row">
        <span class="label">Similarity</span>
        <span>${(this.precedent.similarity * 100).toFixed(1)}%</span>
      </div>
      <div class="detail-row">
        <span class="label">Outcome</span>
        <span>${this.precedent.outcome ?? "—"}</span>
      </div>
      <div class="detail-row">
        <span class="label">Resolution Time</span>
        <span>${this._formatDuration(this.precedent.resolutionTime)}</span>
      </div>
    `;
  }

  private _formatDuration(seconds: number): string {
    if (!seconds) return "—";
    const hours = Math.floor(seconds / 3600);
    if (hours < 24) return `${hours}h`;
    return `${Math.floor(hours / 24)}d`;
  }
}
