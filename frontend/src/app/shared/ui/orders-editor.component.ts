import {
  ChangeDetectorRef,
  Component,
  EventEmitter,
  Input,
  OnDestroy,
  Output,
  inject,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api/api.service';
import { Order } from '../../core/api/api.models';

export type { Order } from '../../core/api/api.models';
interface OrderRow {
  side: string;
  instrument: string;
  millions: number | null;
}
let nextListId = 0;

@Component({
  selector: 'salto-orders-editor',
  imports: [FormsModule],
  templateUrl: './orders-editor.component.html',
})
export class OrdersEditorComponent implements OnDestroy {
  private readonly api = inject(ApiService);
  private readonly detector = inject(ChangeDetectorRef);
  @Output() readonly ordersChange = new EventEmitter<Order[]>();
  readonly listId = `instruments-${++nextListId}`;
  rows: OrderRow[] = [{ side: 'SELL', instrument: '', millions: null }];
  suggestions: { name: string; ticker: string; sector?: string; type?: string }[] = [];
  private emitted?: Order[];
  private timer?: ReturnType<typeof setTimeout>;
  private controller?: AbortController;
  private revision = 0;
  private disposed = false;

  @Input() set orders(value: Order[]) {
    if (value === this.emitted) return;
    this.cancelSearch();
    this.rows = value.length
      ? value.slice(0, 6).map((order) => ({
          side: order.side,
          instrument: order.instrument,
          millions: order.amountEur ? order.amountEur / 1e6 : null,
        }))
      : [{ side: 'SELL', instrument: '', millions: null }];
  }

  add(): void {
    if (this.rows.length >= 6) return;
    this.rows.push({ side: 'BUY', instrument: '', millions: null });
    this.changed();
  }

  remove(index: number): void {
    this.rows.splice(index, 1);
    this.changed();
  }

  changed(): void {
    this.emitted = this.rows.map((row) => ({
      side: row.side,
      instrument: row.instrument.trim(),
      amountEur: Math.round(Number(row.millions) * 1e6),
    }));
    this.ordersChange.emit(this.emitted);
  }

  suggest(text: string): void {
    this.cancelSearch();
    const revision = this.revision;
    if (text.trim().length < 2) {
      this.suggestions = [];
      return;
    }
    this.timer = setTimeout(async () => {
      const controller = (this.controller = new AbortController());
      try {
        const found = await this.api.instruments(text.trim(), { signal: controller.signal });
        if (!this.disposed && revision === this.revision) this.suggestions = found;
      } catch {
        if (!this.disposed && revision === this.revision) this.suggestions = [];
      } finally {
        if (!this.disposed) this.detector.markForCheck();
      }
    }, 180);
  }

  private cancelSearch(): void {
    clearTimeout(this.timer);
    this.controller?.abort();
    this.revision++;
  }

  ngOnDestroy(): void {
    this.disposed = true;
    this.cancelSearch();
  }
}
