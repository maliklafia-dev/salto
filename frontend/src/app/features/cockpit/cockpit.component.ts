import { Component, computed, effect, inject, OnDestroy, signal, untracked } from '@angular/core';
import { ApiService } from '../../core/api/api.service';
import { PortfolioStore } from '../../core/state/portfolio.store';
import { BarListComponent } from '../../shared/charts/bar-list.component';
import { DivergingBarsComponent } from '../../shared/charts/diverging-bars.component';
import { GaugeComponent } from '../../shared/charts/gauge.component';
import { SandboxBannerComponent } from '../../shared/ui/sandbox-banner.component';
import { label, millions, pct } from '../../shared/formatting/format';
import { gaugeLabel } from '../../shared/formatting/labels';

interface Cockpit {
  mandate: string;
  aumEur: number;
  sectorBandPct: number;
  gauges: {
    code: string;
    label: string;
    current: number;
    limit: number;
    unit: string;
    status: string;
  }[];
  issuers: { issuer: string; weightPct: number; headroomPct: number; limitPct: number }[];
  sectors: { sector: string; activePct: number; portfolioPct: number; benchmarkPct: number }[];
}

@Component({
  selector: 'salto-cockpit',
  imports: [BarListComponent, DivergingBarsComponent, GaugeComponent, SandboxBannerComponent],
  templateUrl: './cockpit.component.html',
})
export class CockpitComponent implements OnDestroy {
  private readonly api = inject(ApiService);
  readonly store = inject(PortfolioStore);
  readonly data = signal<Cockpit | null>(null);
  readonly error = signal('');
  readonly millions = millions;
  readonly pct = pct;
  private request?: AbortController;
  readonly breaches = computed(
    () => this.data()?.gauges.filter((item) => item.status === 'BREACH').length ?? 0,
  );
  readonly watch = computed(
    () => this.data()?.gauges.filter((item) => item.status === 'WATCH').length ?? 0,
  );
  readonly gauges = computed(
    () =>
      this.data()?.gauges.map((item) => ({ ...item, label: gaugeLabel(item.code, item.label) })) ??
      [],
  );
  readonly issuers = computed(
    () =>
      this.data()?.issuers.map((item) => ({
        label: item.issuer,
        value: item.weightPct,
        note: 'marge ' + pct(item.headroomPct),
      })) ?? [],
  );
  readonly issuerMax = computed(() =>
    Math.max(...(this.data()?.issuers.map((item) => item.limitPct) ?? []), 1),
  );
  readonly sectors = computed(
    () =>
      this.data()?.sectors.map((item) => ({
        label: label(item.sector),
        value: item.activePct,
        note: `Portefeuille ${pct(item.portfolioPct)} · benchmark ${pct(item.benchmarkPct)}`,
      })) ?? [],
  );

  constructor() {
    effect(() => {
      const id = this.store.fundId();
      const overrides = this.store.sandboxPayload();
      untracked(() => {
        if (id) void this.load(id, overrides);
      });
    });
  }
  private async load(portfolioId: string, overrides?: Record<string, number>): Promise<void> {
    this.request?.abort();
    const controller = (this.request = new AbortController());
    this.data.set(null);
    this.error.set('');
    try {
      const data = await this.api.cockpit(overrides, { portfolioId, signal: controller.signal });
      if (!controller.signal.aborted) this.data.set(data);
    } catch (error) {
      if (!controller.signal.aborted)
        this.error.set(error instanceof Error ? error.message : String(error));
    }
  }
  ngOnDestroy(): void {
    this.request?.abort();
  }
}
