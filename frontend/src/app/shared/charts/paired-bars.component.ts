import { Component, Input } from '@angular/core';
import { pct } from '../formatting/format';
@Component({
  selector: 'salto-paired-bars',
  standalone: true,
  templateUrl: './paired-bars.component.html',
})
export class PairedBarsComponent {
  @Input() items: { label: string; portfolio: number; benchmark: number }[] = [];
  readonly pct = pct;
  width(v: number) {
    return (
      (Math.max(0, v) / Math.max(...this.items.flatMap((i) => [i.portfolio, i.benchmark]), 0.01)) *
      100
    );
  }
}
