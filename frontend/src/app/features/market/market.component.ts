import { Component, ChangeDetectorRef, effect, inject, untracked } from '@angular/core';
import { ApiService } from '../../core/api/api.service';
import { PortfolioStore } from '../../core/state/portfolio.store';
import { PreferencesStore, Preferences } from '../../core/preferences/preferences.store';
import { AlertsStore } from '../../core/alerts/alerts.store';
import { dateTime, decimal2 } from '../../shared/formatting/format';
@Component({ selector: 'salto-market', standalone: true, templateUrl: './market.component.html' })
export class MarketComponent {
  readonly store = inject(PortfolioStore);
  readonly settings = inject(PreferencesStore);
  readonly alerts = inject(AlertsStore);
  private readonly api = inject(ApiService);
  private readonly cdr = inject(ChangeDetectorRef);
  board: any = null;
  connected = false;
  connection = 'Connexion au flux en cours…';
  failure = '';
  pending = false;
  preferences: Preferences = this.settings.get();
  readonly dateTime = dateTime;
  readonly decimal2 = decimal2;
  private refreshCurrent: () => void = () => {};
  constructor() {
    effect((cleanup) => {
      const id = this.store.fundId();
      if (id) cleanup(untracked(() => this.start(id)));
    });
  }
  get qualities(): string[] {
    return [
      ...new Set<string>(
        (this.board?.lines || []).map((line: any) => line.freshness || 'UNAVAILABLE'),
      ),
    ];
  }
  get lines(): any[] {
    return (this.board?.lines || []).filter(
      (line: any) =>
        this.preferences.sources.filter === 'ALL' ||
        line.freshness === this.preferences.sources.filter,
    );
  }
  refresh() {
    this.refreshCurrent();
  }
  private start(portfolioId: string) {
    this.board = null;
    this.failure = '';
    this.connected = false;
    this.connection = 'Connexion au flux en cours…';
    this.preferences = this.settings.get();
    let disposed = false;
    let poll: ReturnType<typeof setTimeout> | undefined;
    let pending: AbortController | null = null;
    let revision = 0;
    const sourceStates = new Map<string, string>();
    const current = () => !disposed && portfolioId === this.store.fundId();
    let renderQueued = false;
    const changed = () => {
      if (renderQueued || !current()) return;
      renderQueued = true;
      // External stream/fetch updates must render even while animation frames are suspended.
      queueMicrotask(() => {
        renderQueued = false;
        if (current()) this.cdr.detectChanges();
      });
    };
    const accept = (value: any) => {
      if (!current() || value?.portfolioId !== portfolioId) return false;
      if (
        !Array.isArray(value.lines) ||
        value.lines.some(
          (line: any) =>
            !line || typeof line.instrumentId !== 'string' || typeof line.name !== 'string',
        )
      ) {
        this.failure = 'Une mise à jour de cours est illisible ; le dernier tableau reste affiché.';
        changed();
        return false;
      }
      if (this.board && Date.parse(value.refreshedAt) < Date.parse(this.board.refreshedAt))
        return false;
      this.board = value;
      for (const line of value.lines) {
        const status = line.provider + ':' + line.freshness;
        if (sourceStates.get(line.instrumentId) !== status) {
          sourceStates.set(line.instrumentId, status);
          this.alerts.add(
            line.name + ' : source ' + line.provider + ', qualité ' + line.freshness + '.',
            line.instrumentId + ':' + status + ':' + line.asOf,
            portfolioId,
          );
        }
      }
      this.failure = '';
      changed();
      return true;
    };
    const schedule = () => {
      if (!current() || this.connected || pending || poll !== undefined) return;
      poll = setTimeout(() => {
        poll = undefined;
        void refresh();
      }, this.preferences.refreshSeconds * 1000);
    };
    const refresh = async () => {
      if (!current() || pending) return;
      pending = new AbortController();
      const before = revision;
      this.pending = true;
      changed();
      try {
        const value = await this.api.quotes({ portfolioId, signal: pending.signal });
        if (before === revision) accept(value);
      } catch (error: any) {
        if (current() && error.name !== 'AbortError')
          this.failure =
            'Actualisation indisponible. Les cours conservés n’ont pas été actualisés : ' +
            error.message;
      } finally {
        pending = null;
        if (current()) {
          this.pending = false;
          changed();
        }
        schedule();
      }
    };
    this.refreshCurrent = () => {
      void refresh();
    };
    const stopAlerts = this.alerts.subscribe(changed);
    const stopPreferences = this.settings.subscribe((value) => {
      const interval = this.preferences.refreshSeconds !== value.refreshSeconds;
      this.preferences = value;
      changed();
      if (interval) {
        clearTimeout(poll);
        poll = undefined;
        schedule();
      }
    });
    const stream = new EventSource(
      '/api/market/stream?portfolioId=' + encodeURIComponent(portfolioId),
    );
    stream.addEventListener('open', () => {
      if (!current()) return;
      if (!this.connected)
        this.alerts.add(
          'Connexion au flux de cours établie.',
          'connected:' + Date.now(),
          portfolioId,
        );
      this.connected = true;
      clearTimeout(poll);
      poll = undefined;
      this.connection = 'Flux connecté · fraîcheur indiquée pour chaque source.';
      changed();
    });
    stream.addEventListener('quotes', (event: MessageEvent) => {
      if (!current()) return;
      try {
        if (accept(JSON.parse(event.data))) revision++;
      } catch {
        this.failure = 'Une mise à jour du flux est illisible ; le dernier tableau reste affiché.';
        changed();
      }
    });
    stream.addEventListener('error', () => {
      if (!current()) return;
      if (this.connected)
        this.alerts.add(
          'Flux interrompu : reconnexion automatique et actualisation de secours.',
          'disconnected:' + Date.now(),
          portfolioId,
        );
      this.connected = false;
      this.connection =
        'Flux déconnecté · reconnexion automatique ; les cours conservés peuvent être anciens.';
      schedule();
      changed();
    });
    void refresh();
    schedule();
    return () => {
      disposed = true;
      clearTimeout(poll);
      pending?.abort();
      stream.close();
      stopAlerts();
      stopPreferences();
    };
  }
}
