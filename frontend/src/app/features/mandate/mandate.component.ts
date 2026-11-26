import { Component, computed, effect, inject, OnDestroy, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api/api.service';
import { PortfolioStore } from '../../core/state/portfolio.store';
import { decimal2 } from '../../shared/formatting/format';
import { parameterLabel, ruleLabel, unitLabel } from '../../shared/formatting/labels';
import { SandboxBannerComponent } from '../../shared/ui/sandbox-banner.component';
import { WidgetComponent } from '../../shared/ui/widget.component';

interface Parameter {
  key: string;
  label: string;
  value: number;
  min: number;
  max: number;
  step: number;
  unit: string;
}
interface Mandate {
  name: string;
  rules: { code: string; description: string; parameters: Parameter[] }[];
}

@Component({
  selector: 'salto-mandate',
  imports: [FormsModule, SandboxBannerComponent, WidgetComponent],
  templateUrl: './mandate.component.html',
})
export class MandateComponent implements OnDestroy {
  private readonly api = inject(ApiService);
  readonly store = inject(PortfolioStore);
  readonly mandate = signal<Mandate | null>(null);
  readonly error = signal('');
  readonly pending = signal<Record<string, number>>({});
  readonly invalid = signal<Set<string>>(new Set());
  readonly preview = signal<any>(null);
  readonly previewError = signal('');
  readonly previewStatus = signal('');
  readonly notice = signal('');
  readonly decimal2 = decimal2;
  readonly parameterLabel = parameterLabel;
  readonly ruleLabel = ruleLabel;
  readonly unitLabel = unitLabel;
  private portfolioId: string | null = null;
  private request?: AbortController;
  private previewRequest?: AbortController;
  private timer?: ReturnType<typeof setTimeout>;
  private revision = 0;
  readonly original = computed(
    () =>
      new Map(
        this.mandate()
          ?.rules.flatMap((rule) => rule.parameters)
          .map((parameter) => [parameter.key, Number(parameter.value)]) ?? [],
      ),
  );
  readonly changes = computed(() => {
    const values = { ...this.store.overrides() };
    for (const [key, value] of Object.entries(this.pending())) {
      if (value === this.original().get(key)) delete values[key];
      else values[key] = value;
    }
    return values;
  });
  readonly canApply = computed(
    () =>
      this.invalid().size === 0 &&
      JSON.stringify(this.changes()) !== JSON.stringify(this.store.overrides()),
  );

  constructor() {
    effect(() => {
      const id = this.store.fundId();
      this.store.overrides();
      untracked(() => {
        if (id) void this.load(id);
      });
    });
  }

  value(parameter: Parameter): number {
    return (
      this.pending()[parameter.key] ??
      this.store.overrides()[parameter.key] ??
      Number(parameter.value)
    );
  }

  private async load(portfolioId: string): Promise<void> {
    this.cancel();
    this.portfolioId = portfolioId;
    this.mandate.set(null);
    this.error.set('');
    this.pending.set({});
    this.invalid.set(new Set());
    this.preview.set(null);
    this.previewStatus.set('');
    const controller = (this.request = new AbortController());
    try {
      const data = await this.api.mandate({ portfolioId, signal: controller.signal });
      if (controller.signal.aborted) return;
      this.mandate.set(data);
      this.schedulePreview();
    } catch (error) {
      if (!controller.signal.aborted)
        this.error.set(error instanceof Error ? error.message : String(error));
    }
  }

  change(parameter: Parameter, value: string | number | null): void {
    const parsed = Number(value);
    const invalid = new Set(this.invalid());
    if (
      value === null ||
      value === '' ||
      !Number.isFinite(parsed) ||
      parsed < Number(parameter.min) ||
      parsed > Number(parameter.max)
    ) {
      invalid.add(parameter.key);
    } else {
      invalid.delete(parameter.key);
      this.pending.update((current) => ({ ...current, [parameter.key]: parsed }));
    }
    this.invalid.set(invalid);
    this.notice.set('');
    this.schedulePreview();
  }

  private schedulePreview(): void {
    const revision = ++this.revision;
    clearTimeout(this.timer);
    this.previewRequest?.abort();
    this.previewError.set('');
    const valid = this.invalid().size === 0;
    this.previewStatus.set(
      valid
        ? 'Aperçu précédent obsolète : recalcul des limites hypothétiques…'
        : 'Corrigez la limite invalide avant de recalculer.',
    );
    if (!valid) return;
    this.timer = setTimeout(async () => {
      const controller = (this.previewRequest = new AbortController());
      const overrides = this.changes();
      try {
        const result = await this.api.cockpit(
          Object.keys(overrides).length ? overrides : undefined,
          { portfolioId: this.portfolioId, signal: controller.signal },
        );
        if (controller.signal.aborted || revision !== this.revision) return;
        this.preview.set(result);
        this.previewStatus.set(
          Object.keys(overrides).length
            ? 'Aperçu hypothétique actualisé · mandat réel inchangé · 0 appel modèle.'
            : 'Mandat réel · 0 appel modèle.',
        );
      } catch (error) {
        if (controller.signal.aborted || revision !== this.revision) return;
        this.preview.set(null);
        this.previewError.set(error instanceof Error ? error.message : String(error));
        this.previewStatus.set('Aperçu précédent obsolète ; recalcul indisponible.');
      }
    }, 300);
  }

  apply(): void {
    if (!this.canApply()) return;
    this.store.setOverrides(this.changes());
    this.notice.set(
      'Bac à sable appliqué : le cockpit, le simulateur et le comparateur utilisent ces limites.',
    );
  }
  reset(): void {
    this.notice.set('');
    this.store.setOverrides({});
  }
  private cancel(): void {
    ++this.revision;
    clearTimeout(this.timer);
    this.request?.abort();
    this.previewRequest?.abort();
  }
  ngOnDestroy(): void {
    this.cancel();
  }
}
