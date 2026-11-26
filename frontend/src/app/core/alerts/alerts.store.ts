import { Injectable, signal } from '@angular/core';
export interface SessionAlert {
  message: string;
  key: string;
  portfolioId: string | null;
  at: string;
}
@Injectable({ providedIn: 'root' })
export class AlertsStore {
  readonly items = signal<SessionAlert[]>([]);
  private readonly listeners = new Set<() => void>();
  add(message: string, key: string, portfolioId: string | null) {
    if (this.items().some((a) => a.key === key && a.portfolioId === portfolioId)) return;
    this.items.update((a) =>
      [{ message: String(message), key, portfolioId, at: new Date().toISOString() }, ...a].slice(
        0,
        100,
      ),
    );
    this.listeners.forEach((l) => l());
  }
  get(portfolioId: string | null) {
    return this.items()
      .filter((a) => a.portfolioId === portfolioId)
      .map((a) => ({ ...a }));
  }
  subscribe(listener: () => void) {
    this.listeners.add(listener);
    return () => {
      this.listeners.delete(listener);
    };
  }
}
