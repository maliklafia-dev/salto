import { ChangeDetectorRef, Component, OnDestroy, effect, inject, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api/api.service';
import { RequestOptions } from '../../core/api/api.models';
import { PortfolioStore } from '../../core/state/portfolio.store';
import { PreferencesStore } from '../../core/preferences/preferences.store';
import { AlertsStore } from '../../core/alerts/alerts.store';
import { examplesFor } from '../../core/commands/demos';
import { decimal2, eur, pct } from '../../shared/formatting/format';
import { OrdersEditorComponent, Order } from '../../shared/ui/orders-editor.component';
import { WidgetComponent } from '../../shared/ui/widget.component';
import { SandboxBannerComponent } from '../../shared/ui/sandbox-banner.component';
import { OpinionPanelComponent } from './opinion-panel.component';
import { RiskPanelComponent } from './risk-panel.component';

@Component({
  selector: 'salto-simulator',
  imports: [
    FormsModule,
    OrdersEditorComponent,
    WidgetComponent,
    SandboxBannerComponent,
    OpinionPanelComponent,
    RiskPanelComponent,
  ],
  templateUrl: './simulator.component.html',
})
export class SimulatorComponent implements OnDestroy {
  private readonly api = inject(ApiService);
  private readonly store = inject(PortfolioStore);
  private readonly preferenceStore = inject(PreferencesStore);
  private readonly alerts = inject(AlertsStore);
  private readonly detector = inject(ChangeDetectorRef);
  preferences = this.preferenceStore.get();
  portfolioId = '';
  orders: Order[] = [];
  size = 100;
  scenario = this.preferences.risk.stressScenario;
  scale = this.preferences.risk.stressScale;
  limit = 10;
  realIssuerLimit: number | null = null;
  limitMin = 1;
  limitMax = 100;
  limitStep = 0.5;
  limitLabel = 'Chargement du mandat…';
  notice = '';
  stressNotice = '';
  failure = '';
  stressError = '';
  opinionError = '';
  opinionNotice = '';
  actionError = '';
  simulation: any;
  compliance: any;
  hypothetical: any;
  risk: any;
  stress: any;
  opinion: any;
  extra: { type: string; data: any } | null = null;
  opinionValid = false;
  actualApproved = false;
  opinionPending = false;
  actionPending = false;
  readonly stressNames: Record<string, string> = {
    EQUITIES_DOWN_20PCT: 'Actions −20 %',
    RATES_UP_100BP: 'Taux +100 points de base',
    OIL_UP_30PCT: 'Pétrole +30 %',
    EUROPEAN_ENERGY_SHOCK: 'Choc énergétique européen',
  };
  readonly stressOptions = Object.entries(this.stressNames);
  readonly decimal2 = decimal2;
  readonly eur = eur;
  private disposed = false;
  private revision = 0;
  private analysisRevision = 0;
  private stressRevision = 0;
  private analysisTimer?: ReturnType<typeof setTimeout>;
  private stressTimer?: ReturnType<typeof setTimeout>;
  private analysisController?: AbortController;
  private stressController?: AbortController;
  private opinionController?: AbortController;
  private actionController?: AbortController;
  private mandateController?: AbortController;
  private readonly stopPreferences: () => void;

  constructor() {
    effect(() => {
      const id = this.store.fundId();
      this.store.overrides();
      untracked(() => this.reset(id));
    });
    this.stopPreferences = this.preferenceStore.subscribe((value) => {
      const changedOpinion =
        JSON.stringify(this.preferences.opinion) !== JSON.stringify(value.opinion);
      const changedStress =
        this.preferences.risk.stressScenario !== value.risk.stressScenario ||
        this.preferences.risk.stressScale !== value.risk.stressScale;
      this.preferences = value;
      if (changedOpinion) this.invalidateOpinion();
      if (changedStress) {
        this.scenario = value.risk.stressScenario;
        this.scale = value.risk.stressScale;
        this.shockChanged();
      }
      this.detector.markForCheck();
    });
  }

  get examples() {
    return examplesFor(this.portfolioId);
  }
  get complete(): boolean {
    return (
      this.orders.length > 0 &&
      this.orders.every(
        (order) =>
          !!order.instrument.trim() && Number.isFinite(order.amountEur) && order.amountEur > 0,
      )
    );
  }
  fraction(value: number | null | undefined): string {
    return value == null ? 'Indisponible' : pct(value * 100);
  }
  private current(controller: AbortController): boolean {
    return !this.disposed && !controller.signal.aborted && this.portfolioId === this.store.fundId();
  }
  private options(controller: AbortController): RequestOptions {
    return { portfolioId: this.portfolioId, signal: controller.signal };
  }
  private currentOrders(): Order[] {
    return this.orders.map((order) => ({
      ...order,
      amountEur: Math.round((order.amountEur * Number(this.size)) / 100),
    }));
  }

  private overrides(): Record<string, number> | undefined {
    const values = { ...(this.store.sandboxPayload() || {}) };
    if (this.realIssuerLimit != null && Number(this.limit) !== this.realIssuerLimit)
      values['issuerLimit'] = Number(this.limit);
    else delete values['issuerLimit'];
    return Object.keys(values).length ? values : undefined;
  }

  private reset(id: string | null): void {
    this.cancelRequests();
    this.portfolioId = id || '';
    this.orders = [];
    this.size = 100;
    this.realIssuerLimit = null;
    this.limitLabel = 'Chargement du mandat…';
    this.simulation =
      this.compliance =
      this.hypothetical =
      this.risk =
      this.stress =
      this.opinion =
        null;
    this.extra = null;
    this.notice =
      this.stressNotice =
      this.failure =
      this.stressError =
      this.opinionError =
      this.opinionNotice =
      this.actionError =
        '';
    this.actualApproved = this.opinionValid = this.opinionPending = this.actionPending = false;
    this.revision++;
    this.analysisRevision++;
    this.stressRevision++;
    if (!id) return;
    const controller = (this.mandateController = new AbortController());
    this.api
      .mandate(this.options(controller))
      .then((mandate) => {
        if (!this.current(controller)) return;
        const parameter = mandate.rules
          .flatMap((rule: any) => rule.parameters)
          .find((item: any) => item.key === 'issuerLimit');
        if (!parameter) {
          this.limitLabel = 'Limite émetteur indisponible dans ce mandat.';
          return;
        }
        this.realIssuerLimit = Number(parameter.value);
        this.limitMin = Number(parameter.min);
        this.limitMax = Number(parameter.max);
        this.limitStep = Number(parameter.step);
        this.limit = this.store.sandboxPayload()?.['issuerLimit'] ?? this.realIssuerLimit;
        this.limitLabel = `${this.limit} % · mandat réel ${this.realIssuerLimit} %`;
      })
      .catch((error: Error) => {
        if (this.current(controller)) this.limitLabel = 'Limite indisponible : ' + error.message;
      })
      .finally(() => {
        if (!this.disposed) this.detector.markForCheck();
      });
  }

  setOrders(orders: Order[]): void {
    this.orders = orders;
    this.size = 100;
    this.scenarioChanged();
  }
  limitChanged(): void {
    this.limitLabel = `${this.limit} % · hypothétique`;
    this.scenarioChanged();
  }
  shockChanged(): void {
    this.invalidateOpinion();
    this.scheduleStress();
  }

  private invalidateOpinion(): void {
    this.revision++;
    this.opinionController?.abort();
    this.opinionController = undefined;
    if (this.opinionPending)
      this.opinionNotice =
        'Évaluation interrompue : le scénario a changé. Demandez un nouvel avis.';
    this.opinionPending = false;
    this.opinionValid = false;
  }

  scenarioChanged(): void {
    if (this.disposed) return;
    this.invalidateOpinion();
    this.actualApproved = false;
    this.analysisRevision++;
    this.analysisController?.abort();
    this.actionController?.abort();
    this.actionPending = false;
    clearTimeout(this.analysisTimer);
    this.notice = 'Scénario modifié : résultats précédents obsolètes, à recalculer.';
    this.failure = this.actionError = '';
    this.extra = null;
    this.analysisTimer = setTimeout(() => void this.analyse(), 300);
    this.scheduleStress();
  }

  private scheduleStress(): void {
    this.stressRevision++;
    this.stressController?.abort();
    clearTimeout(this.stressTimer);
    this.stressNotice = 'Résultat de choc précédent obsolète : recalcul en attente.';
    this.stressTimer = setTimeout(() => void this.runStress(), 300);
  }

  async analyse(): Promise<void> {
    clearTimeout(this.analysisTimer);
    if (this.disposed || !this.portfolioId || !this.complete) return;
    this.analysisController?.abort();
    const controller = (this.analysisController = new AbortController());
    const revision = ++this.analysisRevision;
    const orders = this.currentOrders();
    const overrides = this.overrides();
    this.notice = 'Calcul en cours ; les résultats précédents restent obsolètes.';
    this.actualApproved = false;
    this.failure = '';
    this.detector.markForCheck();
    try {
      const [simulation, compliance, risk, hypothetical] = await Promise.all([
        this.api.simulate(orders, this.options(controller)),
        this.api.check(orders, undefined, this.options(controller)),
        this.api.riskLens(orders, this.options(controller)),
        overrides
          ? this.api.check(orders, overrides, this.options(controller))
          : Promise.resolve(null),
      ]);
      if (!this.current(controller) || revision !== this.analysisRevision) return;
      this.simulation = simulation;
      this.compliance = compliance;
      this.risk = risk;
      this.hypothetical = hypothetical;
      this.actualApproved = compliance.status === 'APPROVED';
      this.notice = 'Résultats actualisés par les moteurs Java · 0 appel modèle.';
      this.alerts.add(
        `Simulation : mandat réel ${this.actualApproved ? 'approuvé' : 'rejeté'}.`,
        `simulation:${JSON.stringify(orders)}:${compliance.status}:${JSON.stringify(overrides)}`,
        this.portfolioId,
      );
    } catch (error: any) {
      if (!this.current(controller) || revision !== this.analysisRevision) return;
      this.failure = error.message;
      this.notice = 'Résultats précédents obsolètes. Corrigez la demande ou relancez le calcul.';
      this.actualApproved = false;
    } finally {
      if (!this.disposed) this.detector.markForCheck();
    }
  }

  private async runStress(): Promise<void> {
    if (this.disposed || !this.portfolioId || !this.complete) return;
    this.stressController?.abort();
    const controller = (this.stressController = new AbortController());
    const revision = ++this.stressRevision;
    this.stressError = '';
    try {
      const result = await this.api.stressTest(
        this.currentOrders(),
        this.scenario,
        Number(this.scale),
        this.options(controller),
      );
      if (!this.current(controller) || revision !== this.stressRevision) return;
      this.stress = result;
      this.stressNotice = 'Choc actualisé par le moteur Java · 0 appel modèle.';
    } catch (error: any) {
      if (!this.current(controller) || revision !== this.stressRevision) return;
      this.stressNotice = 'Le choc n’a pas pu être actualisé.';
      this.stressError = 'Choc non actualisé : ' + error.message;
      this.stress = null;
    } finally {
      if (!this.disposed) this.detector.markForCheck();
    }
  }

  async runAction(type: 'capacity' | 'orderDraft'): Promise<void> {
    if (
      !this.complete ||
      this.disposed ||
      this.actionPending ||
      (type === 'orderDraft' && !this.actualApproved)
    )
      return;
    this.actionController?.abort();
    const controller = (this.actionController = new AbortController());
    const revision = this.analysisRevision;
    this.actionPending = true;
    this.actionError = '';
    try {
      const data =
        type === 'capacity'
          ? await this.api.capacity(
              this.currentOrders(),
              this.overrides(),
              this.options(controller),
            )
          : await this.api.draft(this.currentOrders(), this.options(controller));
      if (this.current(controller) && revision === this.analysisRevision)
        this.extra = { type, data };
    } catch (error: any) {
      if (this.current(controller) && revision === this.analysisRevision) {
        this.extra = null;
        this.actionError = error.message;
      }
    } finally {
      if (!this.disposed && this.actionController === controller) {
        this.actionPending = false;
        this.detector.markForCheck();
      }
    }
  }

  async requestOpinion(): Promise<void> {
    if (this.disposed || !this.complete || this.opinionPending) return;
    this.opinionController?.abort();
    const controller = (this.opinionController = new AbortController());
    const revision = this.revision;
    this.opinionPending = true;
    this.opinion = null;
    this.opinionError = this.opinionNotice = '';
    try {
      const result = await this.api.opinion(
        this.currentOrders(),
        this.preferences.opinion,
        this.options(controller),
      );
      if (
        !this.current(controller) ||
        revision !== this.revision ||
        this.opinionController !== controller
      )
        return;
      this.opinion = result;
      this.opinionValid = true;
    } catch (error: any) {
      if (
        this.current(controller) &&
        revision === this.revision &&
        this.opinionController === controller
      )
        this.opinionError = error.message;
    } finally {
      if (!this.disposed && revision === this.revision && this.opinionController === controller) {
        this.opinionPending = false;
        this.opinionController = undefined;
        this.detector.markForCheck();
      }
    }
  }

  private cancelRequests(): void {
    clearTimeout(this.analysisTimer);
    clearTimeout(this.stressTimer);
    [
      this.analysisController,
      this.stressController,
      this.opinionController,
      this.actionController,
      this.mandateController,
    ].forEach((controller) => controller?.abort());
  }
  ngOnDestroy(): void {
    this.disposed = true;
    this.cancelRequests();
    this.stopPreferences();
  }
}
