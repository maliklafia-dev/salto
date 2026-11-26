import { Component, Input } from '@angular/core';
import { pct } from '../formatting/format';
export interface BarItem {
  label: string;
  value: number;
  sub?: string;
  note?: string;
  alt?: boolean;
  onSelect?: () => void;
  selected?: boolean;
}
@Component({
  selector: 'salto-bar-list',
  standalone: true,
  templateUrl: './bar-list.component.html',
})
export class BarListComponent {
  @Input() items: BarItem[] = [];
  @Input() max?: number;
  readonly pct = pct;
  width(v: number) {
    return Math.max(
      0,
      Math.min(
        100,
        (Math.abs(v) / (this.max ?? Math.max(...this.items.map((i) => i.value), 0.01))) * 100,
      ),
    );
  }
  key(e: KeyboardEvent, item: BarItem) {
    if (item.onSelect && ['Enter', ' '].includes(e.key)) {
      e.preventDefault();
      item.onSelect();
    }
  }
}
