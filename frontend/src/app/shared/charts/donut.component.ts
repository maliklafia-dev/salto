import { Component, Input } from '@angular/core';
import { pct } from '../formatting/format';
@Component({ selector: 'salto-donut', standalone: true, templateUrl: './donut.component.html' })
export class DonutComponent {
  @Input() items: { label: string; value: number }[] = [];
  @Input() title = 'Répartition';
  @Input() center = '';
  @Input() centerSub = '';
  readonly pct = pct;
  get total() {
    return this.items.reduce((n, i) => n + i.value, 0) || 1;
  }
  length(value: number) {
    return (value / this.total) * 2 * Math.PI * 54;
  }
  dash(value: number) {
    const n = this.length(value);
    return Math.max(n - 1, 0) + ' ' + (2 * Math.PI * 54 - n + 1);
  }
  offset(index: number) {
    return -this.items.slice(0, index).reduce((n, i) => n + this.length(i.value), 0);
  }
  get description() {
    return this.title + ' : ' + this.items.map((i) => i.label + ' ' + pct(i.value, 1)).join(', ');
  }
}
