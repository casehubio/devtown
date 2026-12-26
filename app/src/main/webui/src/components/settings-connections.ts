import { LitElement, html, css } from "lit";
import { customElement, state } from "lit/decorators.js";
import { PagesProviderStatusRow } from "@casehubio/pages-auth";
import { PagesConnectButton } from "@casehubio/pages-auth";
import type { ServiceConnection } from "@casehubio/pages-auth";

PagesProviderStatusRow;
PagesConnectButton;

@customElement("settings-connections")
export class SettingsConnections extends LitElement {
  static override styles = css`
    :host {
      display: block;
      padding: 24px;
      max-width: 640px;
    }
    h2 {
      font-size: 18px;
      font-weight: 600;
      margin: 0 0 8px;
    }
    p {
      color: var(--text-secondary, #666);
      font-size: 14px;
      margin: 0 0 24px;
    }
    .provider-section {
      border: 1px solid var(--border-color, #e0e0e0);
      border-radius: 8px;
      padding: 16px;
    }
    .provider-header {
      display: flex;
      align-items: center;
      gap: 12px;
      margin-bottom: 12px;
    }
    .provider-name {
      font-weight: 600;
      font-size: 16px;
    }
  `;

  @state() private connection: ServiceConnection | null = null;
  @state() private loading = true;

  override connectedCallback() {
    super.connectedCallback();
    this.loadConnectionStatus();
  }

  private async loadConnectionStatus() {
    try {
      const res = await fetch("/api/v1/auth/connections/github");
      if (res.ok) {
        this.connection = await res.json();
      }
    } catch {
      // Connection status unavailable — show disconnected state
    } finally {
      this.loading = false;
    }
  }

  override render() {
    return html`
      <h2>Connections</h2>
      <p>Connect your accounts to enable enhanced features.</p>
      <div class="provider-section">
        <div class="provider-header">
          <span class="provider-name">GitHub</span>
        </div>
        ${this.loading
          ? html`<p>Loading...</p>`
          : this.connection
            ? html`<pages-provider-status-row
                .connection=${this.connection}
              ></pages-provider-status-row>`
            : html`<pages-connect-button
                provider="github"
                .authorizationUrl=${"/api/v1/auth/oauth/github/authorize"}
              ></pages-connect-button>`}
      </div>
    `;
  }
}
