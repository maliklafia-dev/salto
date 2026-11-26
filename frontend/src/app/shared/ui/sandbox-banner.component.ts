import { Component, inject } from '@angular/core';
import { PortfolioStore } from '../../core/state/portfolio.store';
import { parameterLabel } from '../formatting/labels';
@Component({
  selector: 'salto-sandbox-banner',
  standalone: true,
  templateUrl: './sandbox-banner.component.html',
})
export class SandboxBannerComponent {
  readonly store = inject(PortfolioStore);
  get changes() {
    return Object.entries(this.store.overrides())
      .map(([k, v]) => parameterLabel(k, k) + ' : ' + v + ' %')
      .join(' · ');
  }
}
