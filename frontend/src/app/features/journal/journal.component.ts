import { Component, inject, OnDestroy, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api/api.service';
import { PortfolioStore } from '../../core/state/portfolio.store';
import { dateTime } from '../../shared/formatting/format';

interface AuditEntry {
  at: string;
  action: string;
  portfolioId: string;
  verdict: string;
  sandbox: boolean;
  summary: string;
  detail: string;
  hash: string;
}
interface Journal {
  integrity: { valid: boolean; checked: number; brokenAt: number };
  status: { enabled: boolean; storage: string };
  entries: AuditEntry[];
}

@Component({
  selector: 'salto-journal',
  imports: [FormsModule],
  templateUrl: './journal.component.html',
})
export class JournalComponent implements OnDestroy {
  private readonly api = inject(ApiService);
  readonly store = inject(PortfolioStore);
  readonly data = signal<Journal | null>(null);
  readonly error = signal('');
  readonly loading = signal(false);
  readonly dateTime = dateTime;
  readonly actions: Record<string, string> = {
    SIMULATION: 'Simulation',
    COMPLIANCE_CHECK: 'Contrôle de conformité',
    CAPACITY_SEARCH: 'Taille maximale',
    SCENARIO_COMPARISON: 'Comparaison de scénarios',
    ORDER_DRAFT: "Brouillon d'ordres",
    ORDER_DRAFT_REFUSED: 'Brouillon refusé',
  };
  readonly actionOptions = Object.entries(this.actions);
  readonly limits = [50, 100, 500, 1000];
  fund = '';
  action = '';
  limit = '100';
  private request?: AbortController;

  constructor() {
    void this.load();
  }
  verdictClass(value: string): string {
    return /REJECTED|NONE/.test(value)
      ? 'bad'
      : /APPROVED|DRAFT|WITHIN_MANDATE/.test(value)
        ? 'ok'
        : /REDUCED/.test(value)
          ? 'warn'
          : 'neutral';
  }
  exportUrl(format: string): string {
    const params = new URLSearchParams({ format, limit: String(this.limit) });
    if (this.fund) params.set('portfolioId', this.fund);
    if (this.action) params.set('action', this.action);
    return '/api/audit/export?' + params.toString();
  }
  async load(): Promise<void> {
    this.request?.abort();
    const controller = (this.request = new AbortController());
    this.data.set(null);
    this.error.set('');
    this.loading.set(true);
    try {
      const data = await this.api.audit(
        { portfolioId: this.fund, action: this.action, limit: String(this.limit) },
        { signal: controller.signal },
      );
      if (!controller.signal.aborted) this.data.set(data);
    } catch (error) {
      if (!controller.signal.aborted)
        this.error.set(error instanceof Error ? error.message : String(error));
    } finally {
      if (!controller.signal.aborted) this.loading.set(false);
    }
  }
  ngOnDestroy(): void {
    this.request?.abort();
  }
}
