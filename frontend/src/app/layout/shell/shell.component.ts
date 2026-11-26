import {
  Component,
  ViewChild,
  HostListener,
  inject,
  signal,
  computed,
  effect,
  OnDestroy,
} from '@angular/core';
import { RouterOutlet, RouterLink, RouterLinkActive } from '@angular/router';
import { ApiService } from '../../core/api/api.service';
import { PortfolioStore } from '../../core/state/portfolio.store';
import {
  ASSISTANT_OVERLAY_QUERY,
  PreferencesStore,
} from '../../core/preferences/preferences.store';
import { Demo } from '../../core/api/api.models';
import { AssistantComponent } from '../assistant/assistant.component';
import { CommandPaletteComponent } from '../command-palette/command-palette.component';
@Component({
  selector: 'salto-root',
  standalone: true,
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    AssistantComponent,
    CommandPaletteComponent,
  ],
  templateUrl: './shell.component.html',
})
export class ShellComponent implements OnDestroy {
  readonly store = inject(PortfolioStore);
  readonly preferences = inject(PreferencesStore);
  private readonly api = inject(ApiService);
  @ViewChild(AssistantComponent) assistant?: AssistantComponent;
  @ViewChild(CommandPaletteComponent) palette?: CommandPaletteComponent;
  readonly ready = signal(false);
  readonly error = signal('');
  readonly dark = signal(false);
  private readonly media = matchMedia(ASSISTANT_OVERLAY_QUERY);
  readonly small = signal(this.media.matches);
  readonly overlay = computed(
    () =>
      this.small() &&
      this.preferences.value().assistant.visible &&
      !this.preferences.value().assistant.collapsed,
  );
  readonly routes = [
    { path: 'portfolio', title: 'Portefeuille', icon: 'M3 3v18h18 M7 14l4-4 3 3 5-6' },
    { path: 'market', title: 'Marchés', icon: 'M3 18l5-7 4 3 8-10 M15 4h5v5' },
    { path: 'cockpit', title: 'Cockpit du mandat', icon: 'M12 14l4-4 M3.3 17a9 9 0 1 1 17.4 0' },
    { path: 'simulator', title: 'Simulateur', icon: 'M4 7h10 M4 17h16 M18 4l3 3-3 3' },
    { path: 'comparator', title: 'Comparateur', icon: 'M4 20V10 M10 20V4 M16 20v-7 M22 20H2' },
    { path: 'mandate', title: 'Mandat', icon: 'M4 6h16 M4 12h16 M4 18h16' },
    {
      path: 'journal',
      title: "Journal d'audit",
      icon: 'M6 3h9l4 4v14H6z M14 3v5h5 M9 13h7 M9 17h7',
    },
    { path: 'settings', title: 'Réglages', icon: 'M4 6h16 M4 12h16 M4 18h16 M8 4v4 M16 10v4' },
  ];
  private readonly changed = () => this.small.set(this.media.matches);
  constructor() {
    let stored: string | null = null;
    try {
      stored = localStorage.getItem('foa-theme');
    } catch {}
    this.applyTheme(
      stored || (matchMedia('(prefers-color-scheme:dark)').matches ? 'dark' : 'light'),
    );
    this.media.addEventListener('change', this.changed);
    effect(() => {
      document.title =
        'SALTO' + (this.store.currentFund() ? ' · ' + this.store.currentFund()!.name : '');
    });
    effect(() => {
      if (this.overlay())
        setTimeout(() => {
          const panel = document.getElementById('copilot');
          if (
            panel &&
            !panel.contains(document.activeElement) &&
            !document.querySelector('dialog[open]')
          )
            document.getElementById('chat-close')?.focus();
        });
    });
    void this.start();
  }
  private async start() {
    try {
      const [status, funds] = await Promise.all([this.api.status(), this.api.funds()]);
      this.store.llmEnabled.set(status.llmEnabled);
      this.store.funds.set(funds);
      this.store.setFund(
        funds.some((f) => f.id === status.defaultPortfolioId)
          ? status.defaultPortfolioId
          : (funds[0]?.id ?? ''),
      );
      this.ready.set(true);
    } catch (error: any) {
      this.error.set('Impossible de joindre le serveur : ' + error.message);
    }
  }
  select(event: Event) {
    this.store.setFund((event.target as HTMLSelectElement).value);
  }
  applyTheme(theme: string) {
    this.dark.set(theme === 'dark');
    document.documentElement.setAttribute('data-theme', theme);
  }
  toggleTheme() {
    const next = this.dark() ? 'light' : 'dark';
    try {
      localStorage.setItem('foa-theme', next);
    } catch {}
    this.applyTheme(next);
  }
  toggleAssistant() {
    const p = this.preferences.get();
    p.assistant.visible = !p.assistant.visible;
    if (p.assistant.visible) p.assistant.collapsed = false;
    this.preferences.save(p);
    if (p.assistant.visible) setTimeout(() => document.getElementById('chat-close')?.focus());
  }
  run(demo: Demo) {
    this.assistant?.reveal();
    void this.assistant?.runDemo(demo);
  }
  focusMain(event: Event) {
    event.preventDefault();
    document.getElementById('main')?.focus();
  }
  @HostListener('document:keydown', ['$event']) keyboard(event: KeyboardEvent) {
    if (document.querySelector('dialog[open]')) return;
    if (event.key === 'Escape' && this.small() && this.preferences.value().assistant.visible) {
      event.preventDefault();
      this.assistant?.hide();
    }
    if (event.key === 'Tab' && this.overlay()) {
      const panel = document.getElementById('copilot');
      if (!panel) return;
      const controls = Array.from(
        panel.querySelectorAll<HTMLElement>(
          'button,input,textarea,select,a[href],summary,[tabindex]',
        ),
      ).filter(
        (c) =>
          !(c as HTMLButtonElement).disabled &&
          c.tabIndex >= 0 &&
          c.getClientRects().length &&
          getComputedStyle(c).visibility !== 'hidden',
      );
      const first = controls[0];
      const last = controls.at(-1);
      if (
        first &&
        (!panel.contains(document.activeElement) ||
          (!event.shiftKey && document.activeElement === last) ||
          (event.shiftKey && document.activeElement === first))
      ) {
        event.preventDefault();
        (event.shiftKey ? last : first)?.focus();
      }
    }
  }
  ngOnDestroy() {
    this.media.removeEventListener('change', this.changed);
  }
}
