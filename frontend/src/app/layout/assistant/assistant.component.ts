import { Component, ElementRef, ViewChild, effect, inject, signal, OnDestroy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api/api.service';
import { PortfolioStore } from '../../core/state/portfolio.store';
import { PreferencesStore } from '../../core/preferences/preferences.store';
import { Demo, ToolWidget } from '../../core/api/api.models';
import { demosFor } from '../../core/commands/demos';
import { WidgetComponent } from '../../shared/ui/widget.component';
import { MarkdownComponent } from '../../shared/ui/markdown.component';
interface Message {
  user: string;
  reply: string;
  widgets: ToolWidget[];
  traces: any[];
  pending: boolean;
}
@Component({
  selector: 'aside[salto-assistant]',
  standalone: true,
  imports: [FormsModule, WidgetComponent, MarkdownComponent],
  templateUrl: './assistant.component.html',
})
export class AssistantComponent implements OnDestroy {
  readonly store = inject(PortfolioStore);
  readonly preferences = inject(PreferencesStore);
  private readonly api = inject(ApiService);
  @ViewChild('thread') thread?: ElementRef<HTMLElement>;
  readonly messages = signal<Message[]>([]);
  readonly busy = signal(false);
  readonly drawerOpen = signal(true);
  readonly notice = signal('');
  input = '';
  private generation = 0;
  private controller?: AbortController;
  private conversation = 'conv-' + crypto.randomUUID();
  constructor() {
    effect(() => {
      this.store.fundId();
      this.generation++;
      this.controller?.abort();
      this.conversation = 'conv-' + crypto.randomUUID();
      this.messages.set([]);
      this.busy.set(false);
      this.drawerOpen.set(true);
    });
  }
  get demos() {
    return this.store.fundId() ? demosFor(this.store.fundId()) : [];
  }
  update(change: Partial<{ visible: boolean; collapsed: boolean; width: number }>) {
    const p = this.preferences.get();
    Object.assign(p.assistant, change);
    this.preferences.save(p);
  }
  hide() {
    this.update({ visible: false });
    setTimeout(() => document.getElementById('chat-toggle')?.focus());
  }
  collapse() {
    this.update({ collapsed: !this.preferences.value().assistant.collapsed });
  }
  reveal() {
    this.update({ visible: true, collapsed: false });
  }
  resize(event: Event) {
    this.update({ width: Number((event.target as HTMLInputElement).value) });
  }
  private touch() {
    this.messages.update((m) => [...m]);
    setTimeout(() => {
      const el = this.thread?.nativeElement;
      if (el) el.scrollTop = el.scrollHeight;
    });
  }
  async runDemo(demo: Demo) {
    if (this.busy()) return;
    if (demo.commands.some((c) => c.arguments['portfolioId'] !== this.store.fundId())) {
      this.notice.set('Le fonds a changé. Relancez la commande pour le fonds actif.');
      return;
    }
    await this.execute(demo.prompt, demo);
  }
  async send() {
    if (!this.store.llmEnabled()) {
      this.notice.set(
        'Le chat libre n’est pas disponible. Utilisez les actions directes du panneau.',
      );
      return;
    }
    const message = this.input;
    if (!message.trim() || this.busy()) return;
    this.input = '';
    await this.execute(message);
  }
  enter(event: KeyboardEvent) {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      void this.send();
    }
  }
  private async execute(text: string, demo?: Demo) {
    const token = ++this.generation;
    const portfolioId = this.store.fundId();
    this.controller = new AbortController();
    const options = { portfolioId, signal: this.controller.signal };
    const message: Message = {
      user: text,
      reply: 'Analyse en cours…',
      widgets: [],
      traces: [],
      pending: true,
    };
    this.messages.update((m) => [...m, message]);
    this.busy.set(true);
    this.drawerOpen.set(false);
    try {
      const commands = demo?.commands ?? [null];
      for (const command of commands) {
        if (token !== this.generation) return;
        const answer = command
          ? await this.api.command(this.conversation, command, options)
          : await this.api.chat(this.conversation, text, options);
        if (token !== this.generation || portfolioId !== this.store.fundId()) return;
        message.widgets.push(...(answer.widgets || []));
        message.reply = answer.reply || 'Résultats calculés par le moteur Java.';
        if (answer.trace) message.traces.push(answer.trace);
        message.pending = false;
        this.touch();
      }
    } catch (error: any) {
      if (token === this.generation && error.name !== 'AbortError') {
        message.reply = demo ? 'Le moteur a refusé la demande.' : 'Erreur : ' + error.message;
        if (demo) message.widgets.push({ type: 'error', data: { error: error.message } });
      }
    } finally {
      if (token === this.generation) {
        message.pending = false;
        this.busy.set(false);
        this.touch();
      }
    }
  }
  trace(trace: any) {
    const parts = [
      trace.route === 'AGENT' ? 'Agent ' + trace.agentId : 'Exécution directe',
      trace.modelCalls + ' appel' + (trace.modelCalls > 1 ? 's' : '') + ' modèle',
    ];
    if (trace.tokens?.input != null)
      parts.push(trace.tokens.input + ' / ' + (trace.tokens.output ?? 0) + ' tokens');
    parts.push(trace.durationMillis + ' ms');
    return parts.join(' · ');
  }
  ngOnDestroy() {
    this.generation++;
    this.controller?.abort();
  }
}
