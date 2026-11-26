import { Routes } from '@angular/router';
import { PortfolioComponent } from './features/portfolio/portfolio.component';
export const routes: Routes = [
  { path: 'portfolio', component: PortfolioComponent },
  {
    path: 'market',
    loadComponent: () =>
      import('./features/market/market.component').then((m) => m.MarketComponent),
  },
  {
    path: 'cockpit',
    loadComponent: () =>
      import('./features/cockpit/cockpit.component').then((m) => m.CockpitComponent),
  },
  {
    path: 'simulator',
    loadComponent: () =>
      import('./features/simulator/simulator.component').then((m) => m.SimulatorComponent),
  },
  {
    path: 'comparator',
    loadComponent: () =>
      import('./features/comparator/comparator.component').then((m) => m.ComparatorComponent),
  },
  {
    path: 'mandate',
    loadComponent: () =>
      import('./features/mandate/mandate.component').then((m) => m.MandateComponent),
  },
  {
    path: 'journal',
    loadComponent: () =>
      import('./features/journal/journal.component').then((m) => m.JournalComponent),
  },
  {
    path: 'settings',
    loadComponent: () =>
      import('./features/settings/settings.component').then((m) => m.SettingsComponent),
  },
  { path: '', pathMatch: 'full', redirectTo: 'portfolio' },
  { path: '**', redirectTo: 'portfolio' },
];
