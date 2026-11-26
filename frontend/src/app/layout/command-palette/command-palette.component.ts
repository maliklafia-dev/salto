import {
  Component,
  ElementRef,
  ViewChild,
  Output,
  EventEmitter,
  HostListener,
  inject,
  signal,
} from '@angular/core';
import { PortfolioStore } from '../../core/state/portfolio.store';
import { demosFor } from '../../core/commands/demos';
import { Demo } from '../../core/api/api.models';
@Component({
  selector: 'salto-command-palette',
  standalone: true,
  templateUrl: './command-palette.component.html',
})
export class CommandPaletteComponent {
  @ViewChild('dialog', { static: true }) dialog!: ElementRef<HTMLDialogElement>;
  @ViewChild('search', { static: true }) search!: ElementRef<HTMLInputElement>;
  @Output() run = new EventEmitter<Demo>();
  private readonly store = inject(PortfolioStore);
  readonly query = signal('');
  private previous: Element | null = null;
  get commands() {
    return (this.store.fundId() ? demosFor(this.store.fundId()) : []).filter((d) =>
      (d.title + ' ' + d.subtitle)
        .toLocaleLowerCase('fr')
        .includes(this.query().trim().toLocaleLowerCase('fr')),
    );
  }
  open() {
    if (this.dialog.nativeElement.open) return;
    this.previous = document.activeElement;
    this.query.set('');
    this.search.nativeElement.value = '';
    this.dialog.nativeElement.showModal();
    this.search.nativeElement.focus();
  }
  dismiss() {
    this.dialog.nativeElement.close();
    if (this.previous instanceof HTMLElement && this.previous.isConnected) this.previous.focus();
  }
  execute(command: Demo) {
    this.dismiss();
    this.run.emit(command);
  }
  cancel(event: Event) {
    event.preventDefault();
    this.dismiss();
  }
  navigate(event: KeyboardEvent) {
    const buttons = Array.from(
      this.dialog.nativeElement.querySelectorAll<HTMLButtonElement>('.command-list button'),
    );
    if (['ArrowDown', 'ArrowUp'].includes(event.key)) {
      event.preventDefault();
      const index = buttons.indexOf(document.activeElement as HTMLButtonElement);
      const next =
        event.key === 'ArrowDown' ? index + 1 : index < 0 ? buttons.length - 1 : index - 1;
      buttons[(next + buttons.length) % buttons.length]?.focus();
    } else if (event.key === 'Enter' && document.activeElement === this.search.nativeElement) {
      event.preventDefault();
      if (this.commands[0]) this.execute(this.commands[0]);
    }
  }
  @HostListener('document:keydown', ['$event']) shortcut(event: KeyboardEvent) {
    if ((event.ctrlKey || event.metaKey) && !event.altKey && event.key.toLowerCase() === 'k') {
      event.preventDefault();
      this.open();
      return;
    }
    const target = event.target;
    const editable =
      target instanceof HTMLElement &&
      (target.isContentEditable || target.closest('input,textarea,select'));
    if (
      !this.store.fundId() ||
      event.repeat ||
      event.ctrlKey ||
      event.metaKey ||
      event.altKey ||
      event.shiftKey ||
      document.querySelector('dialog[open]') ||
      editable
    )
      return;
    if (/^[1-9]$/.test(event.key)) {
      const command = demosFor(this.store.fundId())[Number(event.key) - 1];
      if (command) {
        event.preventDefault();
        this.run.emit(command);
      }
    }
  }
}
