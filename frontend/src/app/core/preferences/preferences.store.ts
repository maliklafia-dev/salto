import { Injectable, signal } from '@angular/core';
export const ASSISTANT_OVERLAY_QUERY = '(max-width: 1280px)';
export const PREFERENCE_KEY = 'foa-console-preferences-v1';
const DEFAULTS = {
  version: 1,
  assistant: { visible: true, collapsed: false, width: 392 },
  risk: { confidence: 95, horizonDays: 1, stressScenario: 'EQUITIES_DOWN_20PCT', stressScale: 1 },
  opinion: { weights: { quantRisk: 35, news: 25, fundamentals: 25, technicals: 15 }, mode: 'FAST' },
  sources: { details: true, filter: 'ALL' },
  refreshSeconds: 30,
};
const SCENARIOS = [
  'RATES_UP_100BP',
  'OIL_UP_30PCT',
  'EQUITIES_DOWN_20PCT',
  'EUROPEAN_ENERGY_SHOCK',
];

const copy = <T>(value: T): T => structuredClone(value);
const within = (value: unknown, low: number, high: number) =>
  typeof value === 'number' && Number.isFinite(value) && value >= low && value <= high;

function validated(value: any): Preferences {
  if (!value || value.version !== 1) throw new Error('Version des réglages non reconnue.');
  const assistant = value.assistant;
  const risk = value.risk;
  const opinion = value.opinion;
  const sources = value.sources;
  if (
    !assistant ||
    typeof assistant.visible !== 'boolean' ||
    typeof assistant.collapsed !== 'boolean' ||
    !within(assistant.width, 320, 560)
  ) {
    throw new Error('La largeur du copilote doit être comprise entre 320 et 560 pixels.');
  }
  if (
    !risk ||
    ![95, 99].includes(risk.confidence) ||
    ![1, 10].includes(risk.horizonDays) ||
    !SCENARIOS.includes(risk.stressScenario) ||
    !within(risk.stressScale, 0, 2)
  ) {
    throw new Error('Les paramètres de risque ne sont pas valides.');
  }
  const names = ['quantRisk', 'news', 'fundamentals', 'technicals'];
  if (
    !opinion ||
    !names.every((name) => within(opinion.weights?.[name], 0, 100)) ||
    Math.abs(names.reduce((sum, name) => sum + opinion.weights[name], 0) - 100) > 1e-8
  ) {
    throw new Error(
      'Les quatre poids doivent être compris entre 0 et 100 et leur somme doit être égale à 100.',
    );
  }
  if (!['FAST', 'DEEP'].includes(opinion.mode))
    throw new Error('Le mode du second avis doit être FAST ou DEEP.');
  if (
    !sources ||
    typeof sources.details !== 'boolean' ||
    !['ALL', 'LIVE', 'STALE', 'DEMO'].includes(sources.filter) ||
    ![30, 60, 120, 300].includes(value.refreshSeconds)
  )
    throw new Error('Les réglages des sources ou de l’actualisation ne sont pas valides.');
  return {
    version: 1,
    assistant: {
      visible: assistant.visible,
      collapsed: assistant.collapsed,
      width: assistant.width,
    },
    risk: {
      confidence: risk.confidence,
      horizonDays: risk.horizonDays,
      stressScenario: risk.stressScenario,
      stressScale: risk.stressScale,
    },
    opinion: {
      weights: Object.fromEntries(names.map((name) => [name, opinion.weights[name]])),
      mode: opinion.mode,
    },
    sources: { details: sources.details, filter: sources.filter },
    refreshSeconds: value.refreshSeconds,
  };
}

function defaultsForViewport(): Preferences {
  const defaults = copy(DEFAULTS);
  defaults.assistant.visible = !globalThis.matchMedia?.(ASSISTANT_OVERLAY_QUERY).matches;
  return defaults;
}

function load() {
  try {
    const stored = localStorage.getItem(PREFERENCE_KEY);
    return stored ? validated(JSON.parse(stored)) : defaultsForViewport();
  } catch {
    return defaultsForViewport();
  }
}

export interface Preferences {
  version: number;
  assistant: { visible: boolean; collapsed: boolean; width: number };
  risk: { confidence: number; horizonDays: number; stressScenario: string; stressScale: number };
  opinion: { weights: Record<string, number>; mode: string };
  sources: { details: boolean; filter: string };
  refreshSeconds: number;
}
@Injectable({ providedIn: 'root' })
export class PreferencesStore {
  readonly value = signal<Preferences>(load());
  private readonly listeners = new Set<(value: Preferences) => void>();
  get() {
    return copy(this.value());
  }
  subscribe(listener: (value: Preferences) => void) {
    this.listeners.add(listener);
    return () => {
      this.listeners.delete(listener);
    };
  }
  save(value: Preferences) {
    const next = validated(value);
    this.value.set(next);
    try {
      localStorage.setItem(PREFERENCE_KEY, JSON.stringify(next));
    } catch {
      /* Browser storage is optional. */
    }
    this.listeners.forEach((l) => l(this.get()));
    return this.get();
  }
  reset() {
    return this.save(defaultsForViewport());
  }
}
