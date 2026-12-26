import { LitElement, html, css, nothing } from 'lit';
import { customElement, property, state } from 'lit/decorators.js';
import { hostStyles, sectionTitleStyles, narrativeStyles, reviewCardStyles } from './shared/shared-styles.js';
import './findings-panel.js';
import '@casehubio/mosaic-approval-gate';
import '@casehubio/mosaic-routing-rationale';
import '@casehubio/mosaic-trust-score-panel';
import '@casehubio/pages-document-diff';

type IntelNodeType = 'case-header' | 'dispatch' | 'findings' | 'human-gate' | 'lifecycle' | 'diff' | '';

interface FindingEntry {
  severity: string;
  category: string;
  filePath: string;
  message: string;
  confidence: number;
  startLine: number | null;
  endLine: number | null;
}

interface CacheEntry {
  promise: Promise<unknown>;
  timestamp: number;
}

const CACHE_TTL_MS = 30_000;

@customElement('intelligence-pane')
export class IntelligencePaneElement extends LitElement {
  @property({ type: String, attribute: 'node-type' }) intelNodeType: IntelNodeType = '';
  @property({ type: Object, attribute: false }) nodeData: Record<string, unknown> = {};
  @property({ type: String }) endpoint = '';
  @property({ type: String, attribute: 'case-id' }) caseId = '';

  @state() private _reviewDetail: Record<string, unknown> | null = null;
  @state() private _precedents: unknown[] = [];
  @state() private _routingExplanation: Record<string, unknown> | null = null;
  @state() private _loading = false;
  @state() private _diffData: { path: string; status: string; before: string | null; after: string | null; patch: string } | null = null;

  private _cache = new Map<string, CacheEntry>();

  static override styles = [
    hostStyles, sectionTitleStyles, narrativeStyles, reviewCardStyles,
    css`
      :host { display: block; height: 100%; overflow: auto; padding: 16px; font-family: var(--pages-font-family, system-ui); }
      .section { margin-bottom: 16px; }
      .section-title { font-size: 11px; text-transform: uppercase; color: var(--pages-neutral-6, #737373); margin-bottom: 6px; font-weight: 600; }
      .finding-card { padding: 8px; border-radius: 4px; margin: 6px 0; border: 1px solid var(--pages-neutral-4, #d4d4d4); }
      .finding-high { border-color: var(--pages-danger-6, #dc2626); background: var(--pages-danger-1, #fef2f2); }
      .finding-medium { border-color: var(--pages-warning-6, #d97706); background: var(--pages-warning-1, #fffbeb); }
      .finding-severity { font-size: 11px; font-weight: 600; }
      .finding-file { font-size: 10px; color: var(--pages-neutral-6, #737373); }
      .precedent-card { padding: 8px; border-radius: 4px; margin: 6px 0; border-left: 3px solid var(--pages-primary-6, #2563eb); background: var(--pages-primary-1, #eff6ff); }
      .pane-title { font-size: 14px; font-weight: 600; margin-bottom: 12px; }
      .meta-row { font-size: 11px; color: var(--pages-neutral-7, #525252); margin-bottom: 4px; }
      .empty { padding: 40px; text-align: center; color: var(--pages-neutral-6, #737373); }
      .data-gap { font-size: 11px; color: var(--pages-neutral-5, #a3a3a3); font-style: italic; }
    `,
  ];

  private async _cachedFetch(url: string): Promise<unknown> {
    const cached = this._cache.get(url);
    if (cached && Date.now() - cached.timestamp < CACHE_TTL_MS) {
      return cached.promise;
    }
    const promise = fetch(url).then(r => r.ok ? r.json() : null);
    this._cache.set(url, { promise, timestamp: Date.now() });
    return promise;
  }

  override willUpdate(changed: Map<string, unknown>): void {
    if (changed.has('intelNodeType') || changed.has('caseId') || changed.has('nodeData')) {
      this._loadData();
    }
  }

  private async _loadData(): Promise<void> {
    if (!this.caseId && this.intelNodeType !== 'lifecycle') return;
    this._loading = true;
    this._reviewDetail = null;
    this._precedents = [];
    this._routingExplanation = null;
    this._diffData = null;

    try {
      switch (this.intelNodeType) {
        case 'case-header': {
          const [detail, precedents, explanation] = await Promise.all([
            this._cachedFetch(`${this.endpoint}/${this.caseId}`),
            this._cachedFetch(`${this.endpoint}/${this.caseId}/similar-cases`),
            this._cachedFetch(`/api/v1/reviews/${this.caseId}/routing-explanation`),
          ]);
          this._reviewDetail = detail as Record<string, unknown>;
          this._precedents = (precedents as unknown[]) ?? [];
          this._routingExplanation = explanation as Record<string, unknown>;
          break;
        }
        case 'dispatch': {
          this._routingExplanation = await this._cachedFetch(
            `/api/v1/reviews/${this.caseId}/routing-explanation`
          ) as Record<string, unknown>;
          break;
        }
        case 'findings': {
          const [detail, precedents] = await Promise.all([
            this._cachedFetch(`${this.endpoint}/${this.caseId}`),
            this._cachedFetch(`${this.endpoint}/${this.caseId}/similar-cases`),
          ]);
          this._reviewDetail = detail as Record<string, unknown>;
          this._precedents = (precedents as unknown[]) ?? [];
          break;
        }
        case 'diff': {
          const filePath = this.nodeData.filePath as string;
          if (filePath) {
            this._diffData = await this._cachedFetch(
              `/api/devtown/reviews/${this.caseId}/diff/${encodeURIComponent(filePath)}`
            ) as typeof this._diffData;
          }
          break;
        }
        case 'human-gate':
        case 'lifecycle':
          break;
      }
    } catch (e) {
      console.warn('Intelligence pane fetch error', e);
    }
    this._loading = false;
  }

  override render() {
    if (!this.intelNodeType) return html`<div class="empty">Select a case or event node to view intelligence</div>`;
    if (this._loading) return html`<div class="empty">Loading...</div>`;

    switch (this.intelNodeType) {
      case 'case-header': return this._renderCaseHeader();
      case 'dispatch': return this._renderDispatch();
      case 'findings': return this._renderFindings();
      case 'human-gate': return this._renderHumanGate();
      case 'lifecycle': return this._renderLifecycle();
      case 'diff': return this._renderDiff();
      default: return html`<div class="empty">Unknown node type</div>`;
    }
  }

  private _renderCaseHeader() {
    const pr = (this._reviewDetail?.pr as Record<string, unknown>) ?? {};
    const selected = this._routingExplanation?.selected as Record<string, unknown> | null;
    const selectedActorId = selected?.actorId as string ?? '';

    return html`
      <div class="pane-title">PR #${pr.prNumber} — ${pr.repo}</div>
      <div class="meta-row">${pr.contributor} · ${pr.linesChanged} lines</div>

      ${this._routingExplanation ? html`
        <div class="section">
          <div class="section-title">Routing</div>
          <agency-routing-rationale .data=${this._routingExplanation}></agency-routing-rationale>
        </div>
      ` : nothing}

      ${selectedActorId ? html`
        <div class="section">
          <div class="section-title">Selected Reviewer</div>
          <agency-trust-score-panel
            mode="compact"
            endpoint="/api/devtown/trust"
            actor-id=${selectedActorId}
          ></agency-trust-score-panel>
        </div>
      ` : nothing}

      ${this._precedents.length > 0 ? html`
        <div class="section">
          <div class="section-title">Similar Past Cases (${this._precedents.length})</div>
          ${this._precedents.slice(0, 5).map((p: unknown) => {
            const prec = p as Record<string, unknown>;
            return html`
              <div class="precedent-card">
                <div style="font-size:12px;font-weight:600">Case ${prec.caseId}</div>
                <div class="meta-row">Similarity: ${Math.round(((prec.similarity as Record<string, unknown>)?.score as number ?? 0) * 100)}%</div>
              </div>
            `;
          })}
        </div>
      ` : nothing}
    `;
  }

  private _renderDispatch() {
    const actorId = this.nodeData.actor as string ?? '';

    return html`
      ${this._routingExplanation ? html`
        <agency-routing-rationale .data=${this._routingExplanation}></agency-routing-rationale>
      ` : html`<div class="data-gap">Routing data loading...</div>`}

      ${actorId ? html`
        <div class="section" style="margin-top:16px">
          <agency-trust-score-panel
            mode="compact"
            endpoint="/api/devtown/trust"
            actor-id=${actorId}
          ></agency-trust-score-panel>
        </div>
      ` : nothing}
    `;
  }

  private _renderFindings() {
    const findings = (this._reviewDetail?.findings as Record<string, FindingEntry[]>) ?? {};
    const allFindings = Object.entries(findings).flatMap(([cap, items]) =>
      items.map(f => ({ ...f, capability: cap }))
    );

    return html`
      <div class="pane-title">Findings (${allFindings.length})</div>

      ${allFindings.map(f => html`
        <div class="finding-card ${f.severity === 'HIGH' ? 'finding-high' : f.severity === 'MEDIUM' ? 'finding-medium' : ''}">
          <div class="finding-severity" style="color:${f.severity === 'HIGH' ? 'var(--pages-danger-7, #b91c1c)' : 'var(--pages-warning-7, #a16207)'}">${f.severity}: ${f.message}</div>
          <div class="finding-file">${f.filePath}${f.startLine ? `:${f.startLine}` : ''} · confidence ${Math.round((f.confidence as number) * 100)}%</div>
        </div>
      `)}

      ${this._precedents.length > 0 ? html`
        <div class="section" style="margin-top:16px">
          <div class="section-title">Precedent Comparison (CBR)</div>
          ${this._precedents.slice(0, 3).map((p: unknown) => {
            const prec = p as Record<string, unknown>;
            return html`
              <div class="precedent-card">
                <div style="font-size:12px">Similar case ${prec.caseId}</div>
                <div class="meta-row">Similarity: ${Math.round(((prec.similarity as Record<string, unknown>)?.score as number ?? 0) * 100)}%</div>
              </div>
            `;
          })}
        </div>
      ` : nothing}
    `;
  }

  private _renderHumanGate() {
    return html`
      <agency-approval-gate
        gate-id=${this.nodeData.workItemId as string ?? ''}
        endpoint="/api/devtown/reviews/${this.caseId}/approval-gate"
        prompt="Review the pull request and approve or reject"
        deadline=${this.nodeData.expiresAt as string ?? ''}
      ></agency-approval-gate>
    `;
  }

  private _renderLifecycle() {
    return html`
      <div class="pane-title">${this.nodeData.eventType ?? 'Event'}</div>
      <div class="meta-row">Actor: ${this.nodeData.actor ?? 'system'}</div>
      <div class="meta-row">Timestamp: ${this.nodeData.timestamp ? new Date(this.nodeData.timestamp as string).toLocaleString() : '—'}</div>
    `;
  }

  private _lastDiffPath: string | null = null;

  private _renderDiff() {
    if (!this._diffData) return html`<div class="data-gap">Loading diff...</div>`;

    const statusLabel = this._diffData.status === 'added' ? 'Added'
      : this._diffData.status === 'removed' ? 'Removed' : 'Modified';

    return html`
      <div class="pane-title">${this._diffData.path.split('/').pop()}</div>
      <div class="meta-row">${statusLabel} · ${this._diffData.path}</div>
      <pages-document-diff id="diff-viewer" style="height: calc(100% - 48px)"></pages-document-diff>
    `;
  }

  override updated(changed: Map<string, unknown>): void {
    if (this.intelNodeType !== 'diff' || !this._diffData) {
      this._lastDiffPath = null;
      return;
    }
    if (this._diffData.path === this._lastDiffPath) return;
    this._lastDiffPath = this._diffData.path;

    const viewer = this.renderRoot.querySelector('#diff-viewer') as HTMLElement & {
      loadContent(panel: 'a' | 'b', content: string, label?: string): void;
    };
    if (!viewer) return;

    if (this._diffData.before != null) {
      viewer.loadContent('a', this._diffData.before, 'Base');
    }
    if (this._diffData.after != null) {
      viewer.loadContent('b', this._diffData.after, 'Head');
    }
  }
}
