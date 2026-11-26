import { computed, Injectable, signal } from '@angular/core';
import { PortfolioSummary } from '../api/api.models';
@Injectable({ providedIn: 'root' })
export class PortfolioStore {
  readonly fundId = signal<string | null>(null);
  readonly funds = signal<PortfolioSummary[]>([]);
  readonly overrides = signal<Record<string, number>>({});
  readonly llmEnabled = signal(false);
  readonly currentFund = computed(() => this.funds().find((f) => f.id === this.fundId()));
  readonly isSandbox = computed(() => Object.keys(this.overrides()).length > 0);
  setFund(id: string) {
    if (id !== this.fundId()) {
      this.fundId.set(id);
      this.overrides.set({});
    }
  }
  setOverrides(values: Record<string, number>) {
    this.overrides.set({ ...values });
  }
  sandboxPayload() {
    return this.isSandbox() ? { ...this.overrides() } : undefined;
  }
}
