import { Component, effect, inject, OnDestroy, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api/api.service';
import { PortfolioStore } from '../../core/state/portfolio.store';
import { comparisonPresetFor } from '../../core/commands/demos';
import { Order, OrdersEditorComponent } from '../../shared/ui/orders-editor.component';
import { SandboxBannerComponent } from '../../shared/ui/sandbox-banner.component';
import { WidgetComponent } from '../../shared/ui/widget.component';

interface Scenario {
  id: number;
  name: string;
  orders: Order[];
}

@Component({
  selector: 'salto-comparator',
  imports: [FormsModule, OrdersEditorComponent, SandboxBannerComponent, WidgetComponent],
  templateUrl: './comparator.component.html',
})
export class ComparatorComponent implements OnDestroy {
  private readonly api = inject(ApiService);
  private readonly store = inject(PortfolioStore);
  readonly scenarios = signal<Scenario[]>([]);
  readonly result = signal<any>(null);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly notice = signal('');
  private request?: AbortController;
  private sequence = 0;

  constructor() {
    effect(() => {
      const id = this.store.fundId();
      untracked(() => {
        this.invalidate();
        this.scenarios.set(
          comparisonPresetFor(id).map((preset) => ({
            id: ++this.sequence,
            name: preset.name,
            orders: preset.orders.map((order) => ({ ...order })),
          })),
        );
      });
    });
    effect(() => {
      this.store.overrides();
      untracked(() => this.invalidate());
    });
  }
  addScenario(): void {
    if (this.scenarios().length >= 4) return;
    this.invalidate();
    this.scenarios.update((items) => [...items, { id: ++this.sequence, name: '', orders: [] }]);
  }
  removeScenario(id: number): void {
    if (this.scenarios().length <= 1) return;
    this.invalidate();
    this.scenarios.update((items) => items.filter((item) => item.id !== id));
  }
  updateOrders(scenario: Scenario, orders: Order[]): void {
    scenario.orders = orders;
    this.invalidate();
  }
  updateName(scenario: Scenario, name: string): void {
    scenario.name = name;
    this.invalidate();
  }
  private invalidate(): void {
    this.request?.abort();
    this.loading.set(false);
    this.result.set(null);
    this.error.set('');
    this.notice.set('');
  }
  async compare(): Promise<void> {
    const payload = this.scenarios()
      .map((scenario, index) => ({
        name: scenario.name.trim() || `Scénario ${index + 1}`,
        orders: scenario.orders.filter(
          (order) =>
            order.instrument.trim() && Number.isFinite(order.amountEur) && order.amountEur > 0,
        ),
      }))
      .filter((scenario) => scenario.orders.length > 0);
    if (!payload.length) {
      this.notice.set("Saisissez les ordres d'au moins un scénario.");
      return;
    }
    this.invalidate();
    const controller = (this.request = new AbortController());
    this.loading.set(true);
    try {
      const result = await this.api.scenarios(payload, this.store.sandboxPayload(), {
        portfolioId: this.store.fundId(),
        signal: controller.signal,
      });
      if (!controller.signal.aborted) this.result.set(result);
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
