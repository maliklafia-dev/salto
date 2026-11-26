import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { PreferencesStore, Preferences } from '../../core/preferences/preferences.store';
interface SettingField {
  key: string;
  label: string;
  choices?: [string | number, string][];
  min?: number;
  max?: number;
  step?: number;
}
@Component({
  selector: 'salto-settings',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './settings.component.html',
})
export class SettingsComponent {
  private readonly preferences = inject(PreferencesStore);
  values: Record<string, any> = {};
  details = true;
  status = '';
  error = '';
  readonly groups: { title: string; description: string; fields: SettingField[] }[] = [
    {
      title: 'Espace de travail',
      description: 'Ces préférences restent dans ce navigateur.',
      fields: [
        {
          key: 'layout',
          label: 'Présentation du copilote',
          choices: [
            ['expanded', 'Visible et développé'],
            ['collapsed', 'Visible et réduit'],
            ['hidden', 'Masqué'],
          ],
        },
        { key: 'width', label: 'Largeur mémorisée du copilote', min: 320, max: 560 },
      ],
    },
    {
      title: 'Lecture du risque',
      description:
        'L’horizon sélectionné s’applique uniquement à la VaR paramétrique. La VaR historique et la CVaR restent à un jour.',
      fields: [
        {
          key: 'confidence',
          label: 'Confiance du risque',
          choices: [
            [95, '95 %'],
            [99, '99 %'],
          ],
        },
        {
          key: 'horizon',
          label: 'Horizon paramétrique',
          choices: [
            [1, '1 jour'],
            [10, '10 jours'],
          ],
        },
        {
          key: 'scenario',
          label: 'Scénario de choc par défaut',
          choices: [
            ['EQUITIES_DOWN_20PCT', 'Actions −20 %'],
            ['RATES_UP_100BP', 'Taux +100 points de base'],
            ['OIL_UP_30PCT', 'Pétrole +30 %'],
            ['EUROPEAN_ENERGY_SHOCK', 'Choc énergétique européen'],
          ],
        },
        { key: 'scale', label: 'Intensité du choc par défaut', min: 0, max: 2, step: 0.1 },
      ],
    },
    {
      title: 'Second avis',
      description:
        'Appliqué à votre prochaine demande explicite. Les quatre poids doivent totaliser 100 %.',
      fields: [
        {
          key: 'mode',
          label: 'Mode du second avis',
          choices: [
            ['FAST', 'Rapide (FAST)'],
            ['DEEP', 'Approfondi (DEEP)'],
          ],
        },
        { key: 'quantRisk', label: 'Poids risque quantitatif', min: 0, max: 100 },
        { key: 'news', label: 'Poids actualités', min: 0, max: 100 },
        { key: 'fundamentals', label: 'Poids fondamentaux', min: 0, max: 100 },
        { key: 'technicals', label: 'Poids techniques', min: 0, max: 100 },
      ],
    },
    {
      title: 'Sources et connexion',
      description:
        'Le filtrage concerne l’affichage des cours. Les fournisseurs et leurs quotas restent contrôlés par le serveur ; les badges de qualité restent visibles.',
      fields: [
        {
          key: 'filter',
          label: 'Filtrer les sources',
          choices: [
            ['ALL', 'Toutes les sources'],
            ['LIVE', 'LIVE'],
            ['STALE', 'STALE'],
            ['DEMO', 'DEMO'],
          ],
        },
        {
          key: 'refresh',
          label: 'Actualisation de secours',
          choices: [
            [30, '30 secondes'],
            [60, '1 minute'],
            [120, '2 minutes'],
            [300, '5 minutes'],
          ],
        },
      ],
    },
  ];
  constructor() {
    this.fill(this.preferences.get());
  }
  private fill(p: Preferences) {
    this.values = {
      layout: !p.assistant.visible ? 'hidden' : p.assistant.collapsed ? 'collapsed' : 'expanded',
      width: p.assistant.width,
      confidence: p.risk.confidence,
      horizon: p.risk.horizonDays,
      scenario: p.risk.stressScenario,
      scale: p.risk.stressScale,
      mode: p.opinion.mode,
      ...p.opinion.weights,
      filter: p.sources.filter,
      refresh: p.refreshSeconds,
    };
    this.details = p.sources.details;
  }
  save(form: HTMLFormElement) {
    this.error = '';
    this.status = '';
    if (!form.checkValidity()) {
      this.error = 'Vérifiez les valeurs et les limites indiquées.';
      form.reportValidity();
      return;
    }
    const v = this.values;
    try {
      const next = this.preferences.get();
      next.assistant = {
        visible: v['layout'] !== 'hidden',
        collapsed: v['layout'] === 'collapsed',
        width: Number(v['width']),
      };
      next.risk = {
        confidence: Number(v['confidence']),
        horizonDays: Number(v['horizon']),
        stressScenario: v['scenario'],
        stressScale: Number(v['scale']),
      };
      next.opinion = {
        mode: v['mode'],
        weights: Object.fromEntries(
          ['quantRisk', 'news', 'fundamentals', 'technicals'].map((k) => [k, Number(v[k])]),
        ),
      };
      next.sources = { details: this.details, filter: v['filter'] };
      next.refreshSeconds = Number(v['refresh']);
      this.preferences.save(next);
      this.status =
        'Réglages appliqués. Leur mémorisation dépend de l’autorisation de stockage du navigateur.';
    } catch (error: any) {
      this.error = error.message;
    }
  }
  reset() {
    this.fill(this.preferences.reset());
    this.error = '';
    this.status = 'Réglages réinitialisés.';
  }
}
