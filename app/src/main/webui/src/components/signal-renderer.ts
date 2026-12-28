import { LitElement, html, css } from "lit";
import { customElement, property } from "lit/decorators.js";

@customElement("devtown-signal-renderer")
export class DevtownSignalRenderer extends LitElement {
  @property({ type: Object }) signal: any;

  static styles = css`
    :host { display: block; padding: var(--pages-spacing-sm, 8px); }
    .signal-type { font-weight: 600; text-transform: uppercase; font-size: 0.75rem; }
    .confidence { color: var(--pages-color-text-secondary, #666); }
    .key-facts { list-style: none; padding: 0; margin: var(--pages-spacing-xs, 4px) 0 0; }
    .key-facts li { padding: var(--pages-spacing-xs, 4px) 0; border-bottom: 1px solid var(--pages-color-border, #e0e0e0); }
  `;

  connectedCallback() {
    super.connectedCallback();
    this.addEventListener("step-selected", ((e: CustomEvent) => {
      this.signal = e.detail;
    }) as EventListener);
  }

  render() {
    if (!this.signal) return html``;
    return html`
      <div class="signal-type">${this.signal.type}</div>
      <div>${this.signal.summary}</div>
      <div class="confidence">Confidence: ${(this.signal.confidence * 100).toFixed(0)}%</div>
      ${this.signal.keyFacts?.length ? html`
        <ul class="key-facts">
          ${this.signal.keyFacts.map((f: string) => html`<li>${f}</li>`)}
        </ul>
      ` : html``}
    `;
  }
}
