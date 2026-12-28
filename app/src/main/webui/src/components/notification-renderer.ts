import { LitElement, html, css } from "lit";
import { customElement, property } from "lit/decorators.js";

@customElement("devtown-notification-renderer")
export class DevtownNotificationRenderer extends LitElement {
  @property({ type: Object }) notification: any;

  static styles = css`
    :host { display: block; padding: var(--pages-spacing-sm, 8px); }
    .type-badge {
      display: inline-block; padding: 2px 8px;
      border-radius: var(--pages-radius-sm, 4px);
      font-size: 0.7rem; text-transform: uppercase; font-weight: 600;
    }
    .review-assignment { background: var(--pages-color-info-subtle, #e3f2fd); color: var(--pages-color-info, #1565c0); }
    .sla-breach { background: var(--pages-color-danger-subtle, #fce4ec); color: var(--pages-color-danger, #c62828); }
    .merge-outcome { background: var(--pages-color-success-subtle, #e8f5e9); color: var(--pages-color-success, #2e7d32); }
    .approval-gate { background: var(--pages-color-warning-subtle, #fff3e0); color: var(--pages-color-warning, #e65100); }
    .details { margin-top: var(--pages-spacing-xs, 4px); font-size: 0.85rem; }
  `;

  connectedCallback() {
    super.connectedCallback();
    this.addEventListener("notification-action", ((e: CustomEvent) => {
      const { notificationId, action } = e.detail;
      if (action === "jump-to-pr" && this.notification?.actionUrl) {
        window.open(this.notification.actionUrl, "_blank");
      }
    }) as EventListener);
  }

  render() {
    if (!this.notification) return html``;
    const n = this.notification;
    const category = n.category ?? "unknown";
    return html`
      <span class="type-badge ${category}">${category.replace(/-/g, " ")}</span>
      <div class="details">${n.body ?? n.title ?? ""}</div>
    `;
  }
}
