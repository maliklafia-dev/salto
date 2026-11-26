import { Component, Input } from '@angular/core';
import { decimal2 } from '../formatting/format';
import { unitLabel } from '../formatting/labels';
@Component({ selector: 'salto-gauge', standalone: true, templateUrl: './gauge.component.html' })
export class GaugeComponent {
  @Input({ required: true }) data!: {
    label: string;
    current: number;
    limit: number;
    unit: string;
    status: string;
  };
  readonly decimal2 = decimal2;
  readonly unitLabel = unitLabel;
  get ratio() {
    return this.data.limit > 0
      ? Math.min(this.data.current / this.data.limit, 1)
      : this.data.current > 0
        ? 1
        : 0;
  }
  get status() {
    return (
      (
        {
          OK: { css: 'ok', badge: 'ok', text: '✓ Conforme' },
          WATCH: { css: 'watch', badge: 'warn', text: '! À surveiller' },
          BREACH: { css: 'breach', badge: 'bad', text: '✕ Dépassement' },
        } as Record<string, any>
      )[this.data.status] ?? { css: 'ok', badge: 'ok', text: '✓ Conforme' }
    );
  }
  arc(ratio: number) {
    const a = Math.PI * (1 - ratio);
    return (
      'M 12 60 A 48 48 0 0 1 ' +
      (60 + 48 * Math.cos(a)).toFixed(2) +
      ' ' +
      (60 - 48 * Math.sin(a)).toFixed(2)
    );
  }
}
