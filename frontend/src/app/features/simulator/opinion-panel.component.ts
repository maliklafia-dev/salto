import {
  ChangeDetectorRef,
  Component,
  Input,
  OnChanges,
  OnDestroy,
  SimpleChanges,
  inject,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api/api.service';
import { dateTime, decimal2, pct } from '../../shared/formatting/format';

@Component({
  selector: 'salto-opinion-panel',
  imports: [FormsModule],
  templateUrl: './opinion-panel.component.html',
})
export class OpinionPanelComponent implements OnChanges, OnDestroy {
  @Input({ required: true }) opinion: any;
  @Input({ required: true }) portfolioId!: string;
  @Input() valid = true;
  private readonly api = inject(ApiService);
  private readonly detector = inject(ChangeDetectorRef);
  private controller?: AbortController;
  private disposed = false;
  manager = '';
  decision = '';
  reason = '';
  pending = false;
  recorded = false;
  feedback = '';
  error = '';
  readonly decimal2 = decimal2;
  readonly pct = pct;
  readonly dateTime = dateTime;
  readonly layerNames: Record<string, string> = {
    QUANT_RISK: 'Risque quantitatif',
    NEWS: 'Actualités',
    FUNDAMENTALS: 'Fondamentaux',
    TECHNICALS: 'Techniques',
  };
  readonly signals: Record<string, string> = {
    FAVORABLE: 'Favorable',
    CAUTION: 'Prudence',
    UNFAVORABLE: 'Défavorable',
  };

  metrics(values: Record<string, number> | undefined): [string, number][] {
    return Object.entries(values || {});
  }
  tokens(value: number | null | undefined): string {
    return value == null || value < 0 ? 'inconnus' : String(value);
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['opinion']) {
      this.controller?.abort();
      this.manager = this.decision = this.reason = this.feedback = this.error = '';
      this.pending = this.recorded = false;
    }
    if (!this.valid) {
      this.controller?.abort();
      this.pending = false;
      if (!this.recorded) this.feedback = '';
    }
  }

  async submit(): Promise<void> {
    if (!this.valid || this.disposed || this.pending || this.recorded) return;
    if (
      !this.manager.trim() ||
      !this.reason.trim() ||
      !['PROCEED', 'ABANDON'].includes(this.decision)
    )
      return;
    const controller = (this.controller = new AbortController());
    this.pending = true;
    this.error = '';
    this.feedback = 'Enregistrement en cours…';
    try {
      await this.api.recordDivergence(
        {
          opinionId: this.opinion.opinionId,
          managerId: this.manager.trim(),
          proceed: this.decision === 'PROCEED',
          justification: this.reason.trim(),
        },
        { portfolioId: this.portfolioId, signal: controller.signal },
      );
      if (this.disposed || controller.signal.aborted) return;
      this.recorded = true;
      this.feedback = 'Décision enregistrée pour cet avis dans le journal d’audit.';
    } catch (failure: any) {
      if (this.disposed || controller.signal.aborted) return;
      this.feedback = '';
      this.error = failure.message;
    } finally {
      if (!this.disposed && this.controller === controller) {
        this.pending = false;
        this.detector.markForCheck();
      }
    }
  }

  ngOnDestroy(): void {
    this.disposed = true;
    this.controller?.abort();
  }
}
