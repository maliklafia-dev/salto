import { Component, Input } from '@angular/core';
import { Preferences } from '../../core/preferences/preferences.store';
import { dateTime, decimal2, pct } from '../../shared/formatting/format';

@Component({ selector: 'salto-risk-panel', templateUrl: './risk-panel.component.html' })
export class RiskPanelComponent {
  @Input({ required: true }) report: any;
  @Input({ required: true }) preferences!: Preferences;
  readonly dateTime = dateTime;
  get available(): boolean {
    return !!this.report.before && !!this.report.after && this.report.status === 'OK';
  }
  get quality(): string {
    return (
      [...new Set((this.report.sources || []).map((source: any) => source.freshness))].join(
        ' / ',
      ) || 'UNAVAILABLE'
    );
  }
  get metrics(): { title: string; key: string; fraction: boolean }[] {
    const { confidence, horizonDays } = this.preferences.risk;
    return [
      { title: 'Volatilité annualisée', key: 'volatility', fraction: true },
      {
        title: `VaR historique ${confidence} % · 1 jour`,
        key: `historicalVar${confidence}`,
        fraction: true,
      },
      {
        title: `CVaR historique ${confidence} % · 1 jour`,
        key: `historicalCvar${confidence}`,
        fraction: true,
      },
      {
        title: `VaR paramétrique ${confidence} % · ${horizonDays} jour(s)`,
        key: `parametricVar${confidence}${horizonDays === 10 ? 'TenDays' : ''}`,
        fraction: true,
      },
      { title: 'Bêta vs benchmark', key: 'beta', fraction: false },
      { title: 'Perte maximale historique', key: 'maxDrawdown', fraction: true },
    ];
  }
  value(value: number | null | undefined, fraction: boolean): string {
    return value == null ? 'Indisponible' : fraction ? pct(value * 100) : decimal2(value);
  }
}
