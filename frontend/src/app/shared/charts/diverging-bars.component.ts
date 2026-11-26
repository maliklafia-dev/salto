import { Component, Input } from '@angular/core';
import { signedPt } from '../formatting/format';
@Component({
  selector: 'salto-diverging-bars',
  standalone: true,
  templateUrl: './diverging-bars.component.html',
})
export class DivergingBarsComponent {
  @Input() items: { label: string; value: number; ghost?: number; note?: string }[] = [];
  @Input() band?: number;
  readonly signedPt = signedPt;
  width(v: number) {
    return (
      (Math.abs(v) /
        Math.max(
          ...this.items.flatMap((i) => [Math.abs(i.value), Math.abs(i.ghost ?? 0)]),
          this.band ?? 0,
          0.5,
        )) *
      50
    );
  }
}
