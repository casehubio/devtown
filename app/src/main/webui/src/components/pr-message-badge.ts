import { LitElement, html, css } from "lit";
import { customElement, property } from "lit/decorators.js";

@customElement("devtown-pr-message-badge")
export class DevtownPrMessageBadge extends LitElement {
  @property({ type: Object }) message: any;

  static styles = css`
    :host { display: inline-block; }
    .badge {
      display: inline-block; padding: 1px 6px;
      border-radius: var(--pages-radius-sm, 4px);
      font-size: 0.65rem; text-transform: uppercase; font-weight: 600;
      margin-right: var(--pages-spacing-xs, 4px);
    }
    .COMMAND { background: var(--pages-color-info-subtle, #e3f2fd); color: var(--pages-color-info, #1565c0); }
    .DONE { background: var(--pages-color-success-subtle, #e8f5e9); color: var(--pages-color-success, #2e7d32); }
    .DECLINE { background: var(--pages-color-warning-subtle, #fff3e0); color: var(--pages-color-warning, #e65100); }
    .FAILURE { background: var(--pages-color-danger-subtle, #fce4ec); color: var(--pages-color-danger, #c62828); }
    .STATUS { background: var(--pages-color-text-secondary-subtle, #f5f5f5); color: var(--pages-color-text-secondary, #666); }
    .EVENT { background: var(--pages-color-text-secondary-subtle, #f0f0f0); color: var(--pages-color-text-secondary, #888); }
  `;

  connectedCallback() {
    super.connectedCallback();
    this.addEventListener("message-action", ((e: CustomEvent) => {
      this.message = e.detail;
    }) as EventListener);
  }

  render() {
    if (!this.message) return html``;
    const type = this.message.type ?? "EVENT";
    const label = this._typeLabel(type);
    return html`<span class="badge ${type}">${label}</span>`;
  }

  private _typeLabel(type: string): string {
    switch (type) {
      case "COMMAND": return "review";
      case "DONE": return "approved";
      case "DECLINE": return "declined";
      case "FAILURE": return "failed";
      case "STATUS": return "update";
      case "EVENT": return "event";
      default: return type.toLowerCase();
    }
  }
}
