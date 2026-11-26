import { Component, Input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { BarListComponent } from '../charts/bar-list.component';
import { DivergingBarsComponent } from '../charts/diverging-bars.component';
import { GaugeComponent } from '../charts/gauge.component';
import { decimal2, eur, millions, number, pct, signedPt, label } from '../formatting/format';
import { gaugeLabel } from '../formatting/labels';
@Component({
  selector: 'salto-widget',
  standalone: true,
  imports: [CommonModule, BarListComponent, DivergingBarsComponent, GaugeComponent],
  templateUrl: './widget.component.html',
})
export class WidgetComponent {
  @Input() type = '';
  @Input() data: any;
  @Input() inView = false;
  readonly decimal2 = decimal2;
  readonly eur = eur;
  readonly millions = millions;
  readonly number = number;
  readonly pct = pct;
  readonly signedPt = signedPt;
  readonly label = label;
  readonly gaugeLabel = gaugeLabel;
  showJson = false;
  notice = '';
  get title(): string {
    const d = this.data;
    return (
      (
        {
          exposure: 'Exposition réelle · ' + label(d.exposureType) + ' = ' + label(d.exposureValue),
          breakdown: 'Répartition · ' + label(d.exposureType),
          simulation: 'Simulation what-if',
          compliance: 'Contrôle pré-trade',
          capacity: 'Taille maximale conforme',
          cockpit: 'Cockpit du mandat',
          scenarios: 'Comparaison de scénarios',
          orderDraft: "Brouillon d'ordres " + d.draftId,
          overview: d.name,
        } as Record<string, string>
      )[this.type] || ''
    );
  }
  get subtitle(): string {
    const d = this.data;
    return (
      (
        {
          exposure: 'Look-through des fonds détenus',
          breakdown: "Après look-through, en % de l'actif",
          simulation: 'Écarts actifs vs ' + d.benchmark + ' (look-through)',
          compliance: d.mandate,
          capacity: "Les mêmes ordres, mis à l'échelle",
          cockpit: d.mandate,
          scenarios: d.mandate,
          orderDraft: 'Destination : ' + d.destination + ' · statut ' + d.status,
          overview: 'Benchmark ' + d.benchmark + ' · ' + d.mandate,
        } as Record<string, string>
      )[this.type] || ''
    );
  }
  get capability() {
    return (
      {
        exposure: 'look_through_exposure',
        breakdown: 'look_through_exposure',
        simulation: 'simulate_portfolio_impact',
        capacity: 'find_max_compliant_size',
        cockpit: 'get_mandate_cockpit',
        scenarios: 'compare_scenarios',
        orderDraft: 'prepare_order_draft',
        overview: 'get_portfolio_overview',
      } as Record<string, string>
    )[this.type];
  }
  get bars() {
    const d = this.data;
    if (this.type === 'exposure')
      return d.contributions.slice(0, 12).map((c: any) => ({
        label: c.name,
        sub: c.via === 'Direct' ? 'direct' : 'via ' + c.via,
        value: c.weightPct,
        alt: c.via !== 'Direct',
      }));
    if (this.type === 'breakdown')
      return d.weights
        .slice(0, 14)
        .map((w: any) => ({ label: label(w.label), value: w.weightPct }));
    return d.holdings.slice(0, 10).map((h: any) => ({
      label: h.name,
      sub: h.type === 'FUND' ? 'fonds' : h.ticker,
      value: h.weightPct,
      alt: h.type === 'FUND',
    }));
  }
  get drift() {
    return [...this.data.drift]
      .sort((a, b) => Math.abs(b.activeAfterPct) - Math.abs(a.activeAfterPct))
      .slice(0, 10)
      .map((r: any) => ({
        label: r.name,
        value: r.activeAfterPct,
        ghost: r.activeBeforePct,
        note:
          'Avant ' +
          signedPt(r.activeBeforePct) +
          ' · poids après ' +
          pct(r.portfolioAfterPct) +
          ' · benchmark ' +
          pct(r.benchmarkPct),
      }));
  }
  get issuerBars() {
    return this.data.issuers.slice(0, 5).map((i: any) => ({
      label: i.issuer,
      value: i.weightPct,
      note: 'marge ' + pct(i.headroomPct),
    }));
  }
  get issuerMax() {
    return Math.max(...this.data.issuers.slice(0, 5).map((i: any) => i.limitPct), 1);
  }
  get sectorBars() {
    return this.data.sectors.slice(0, 6).map((s: any) => ({
      label: label(s.sector),
      value: s.activePct,
      note: 'Portefeuille ' + pct(s.portfolioPct) + ' · benchmark ' + pct(s.benchmarkPct),
    }));
  }
  get violations() {
    return (this.data.requestedViolations || []).filter((r: any) => !r.passed);
  }
  maximum(order: any) {
    return this.data.maximalOrders.find(
      (o: any) => o.side === order.side && o.ticker === order.ticker,
    )?.amountEur;
  }
  get capacityStatus() {
    return (
      {
        WITHIN_MANDATE: { css: 'ok', text: '✓ Le montant demandé est conforme' },
        REDUCED: {
          css: 'warn',
          text:
            '! Taille maximale conforme : ' +
            decimal2(this.data.scalePercent) +
            ' % du montant demandé',
        },
        NONE: { css: 'bad', text: '✕ Aucune taille ne rend ces ordres conformes' },
      } as Record<string, any>
    )[this.data.status];
  }
  get columns() {
    return [this.data.baseline, ...this.data.scenarios];
  }
  readonly metrics = [
    { title: 'Tracking error', key: 'trackingErrorPct', format: pct, best: true },
    { title: 'Active share', key: 'activeSharePct', format: pct, best: false },
    { title: 'Intensité carbone', key: 'carbonIntensity', format: decimal2, best: true },
    { title: 'Cash', key: 'cashPct', format: pct, best: false },
    { title: 'Rotation', key: 'turnoverPct', format: pct, best: true },
  ];
  best(column: any, key: string, index: number) {
    const valid = this.data.scenarios.filter((s: any) => !s.failure);
    return (
      index > 0 && valid.length > 1 && column[key] === Math.min(...valid.map((s: any) => s[key]))
    );
  }
  transmit() {
    this.notice =
      'Brouillon ' +
      this.data.draftId +
      " transmis à la table (simulation). Aucun ordre réel n'est envoyé.";
  }
}
