import { Component, computed, effect, inject, OnDestroy, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api/api.service';
import { PortfolioStore } from '../../core/state/portfolio.store';
import { BarListComponent } from '../../shared/charts/bar-list.component';
import { DonutComponent } from '../../shared/charts/donut.component';
import { PairedBarsComponent } from '../../shared/charts/paired-bars.component';
import { label, millions, pct, signedPt } from '../../shared/formatting/format';

interface Weight {
  label: string;
  weightPct: number;
}
interface Holding {
  name: string;
  type: string;
  sector: string;
  country: string;
  weightPct: number;
  benchmarkWeightPct: number;
}
interface Overview {
  name: string;
  benchmark: string;
  mandate: string;
  aumEur: number;
  cashWeightPct: number;
  trackingErrorPct: number;
  activeSharePct: number;
  sectors: Weight[];
  benchmarkSectors: Weight[];
  holdings: Holding[];
}
interface ExposureDetail {
  totalPct: number;
  directPct: number;
  lookThroughPct: number;
  contributions: { name: string; via: string; weightPct: number }[];
}

@Component({
  selector: 'salto-portfolio',
  imports: [FormsModule, BarListComponent, DonutComponent, PairedBarsComponent],
  templateUrl: './portfolio.component.html',
})
export class PortfolioComponent implements OnDestroy {
  private readonly api = inject(ApiService);
  private readonly store = inject(PortfolioStore);
  readonly overview = signal<Overview | null>(null);
  readonly error = signal('');
  readonly exposureError = signal('');
  readonly detailError = signal('');
  readonly weights = signal<Weight[]>([]);
  readonly detail = signal<ExposureDetail | null>(null);
  readonly selected = signal<string | null>(null);
  readonly exposureLoading = signal(false);
  readonly detailLoading = signal(false);
  readonly types = [
    ['SECTOR', 'Secteur'],
    ['COUNTRY', 'Pays'],
    ['CURRENCY', 'Devise'],
    ['ISSUER', 'Émetteur'],
  ];
  exposureType = 'SECTOR';
  readonly label = label;
  readonly millions = millions;
  readonly pct = pct;
  readonly signedPt = signedPt;
  private portfolioId: string | null = null;
  private overviewRequest?: AbortController;
  private exposureRequest?: AbortController;
  private detailRequest?: AbortController;

  readonly positions = computed(() =>
    [...(this.overview()?.holdings ?? [])].sort((a, b) => b.weightPct - a.weightPct),
  );
  readonly fundCount = computed(
    () => this.positions().filter((item) => item.type === 'FUND').length,
  );
  readonly sectorCount = computed(() => String(this.overview()?.sectors.length ?? 0));
  readonly sectors = computed(() => {
    const source = this.overview()?.sectors ?? [];
    const rows = source
      .slice(0, 7)
      .map((item) => ({ label: label(item.label), value: item.weightPct }));
    const rest = source.slice(7).reduce((total, item) => total + item.weightPct, 0);
    if (rest > 0.05) rows.push({ label: 'Autres', value: rest });
    return rows;
  });
  readonly pairedSectors = computed(() => {
    const data = this.overview();
    if (!data) return [];
    const benchmark = new Map(data.benchmarkSectors.map((item) => [item.label, item.weightPct]));
    const portfolio = new Map(data.sectors.map((item) => [item.label, item.weightPct]));
    return [...new Set([...portfolio.keys(), ...benchmark.keys()])]
      .map((name) => ({
        label: label(name),
        portfolio: portfolio.get(name) ?? 0,
        benchmark: benchmark.get(name) ?? 0,
      }))
      .sort((a, b) => Math.max(b.portfolio, b.benchmark) - Math.max(a.portfolio, a.benchmark))
      .slice(0, 10);
  });
  readonly exposureRows = computed(() =>
    this.weights()
      .slice(0, 12)
      .map((item) => ({
        label: label(item.label),
        value: item.weightPct,
        selected: item.label === this.selected(),
        onSelect: () => this.openExposure(item.label),
      })),
  );

  constructor() {
    effect(() => {
      const id = this.store.fundId();
      untracked(() => {
        if (id) void this.load(id);
      });
    });
  }

  private async load(id: string): Promise<void> {
    this.cancel();
    this.portfolioId = id;
    this.overview.set(null);
    this.error.set('');
    this.exposureType = 'SECTOR';
    const controller = (this.overviewRequest = new AbortController());
    try {
      const overview = await this.api.overview({ portfolioId: id, signal: controller.signal });
      if (controller.signal.aborted) return;
      this.overview.set(overview);
      void this.loadExposure();
    } catch (error) {
      if (!controller.signal.aborted)
        this.error.set(error instanceof Error ? error.message : String(error));
    }
  }

  async loadExposure(): Promise<void> {
    this.exposureRequest?.abort();
    this.detailRequest?.abort();
    this.selected.set(null);
    this.detail.set(null);
    this.detailError.set('');
    this.detailLoading.set(false);
    this.weights.set([]);
    this.exposureError.set('');
    this.exposureLoading.set(true);
    const controller = (this.exposureRequest = new AbortController());
    try {
      const data = await this.api.exposure(this.exposureType, undefined, {
        portfolioId: this.portfolioId,
        signal: controller.signal,
      });
      if (!controller.signal.aborted) this.weights.set(data.weights);
    } catch (error) {
      if (!controller.signal.aborted)
        this.exposureError.set(error instanceof Error ? error.message : String(error));
    } finally {
      if (!controller.signal.aborted) this.exposureLoading.set(false);
    }
  }

  async openExposure(value: string): Promise<void> {
    this.detailRequest?.abort();
    this.selected.set(value);
    this.detail.set(null);
    this.detailError.set('');
    this.detailLoading.set(true);
    const controller = (this.detailRequest = new AbortController());
    try {
      const data = await this.api.exposure(this.exposureType, value, {
        portfolioId: this.portfolioId,
        signal: controller.signal,
      });
      if (!controller.signal.aborted) this.detail.set(data);
    } catch (error) {
      if (!controller.signal.aborted)
        this.detailError.set(error instanceof Error ? error.message : String(error));
    } finally {
      if (!controller.signal.aborted) this.detailLoading.set(false);
    }
  }

  private cancel(): void {
    this.overviewRequest?.abort();
    this.exposureRequest?.abort();
    this.detailRequest?.abort();
  }
  ngOnDestroy(): void {
    this.cancel();
  }
}
