import { inject, Injectable } from '@angular/core';
import { PortfolioStore } from '../state/portfolio.store';
import { CapabilityCommand, ChatResponse, RequestOptions, PortfolioSummary } from './api.models';
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly store = inject(PortfolioStore);
  private async request<T = any>(
    path: string,
    options: RequestOptions & { method?: string; body?: unknown } = {},
  ): Promise<T> {
    const response = await fetch(path, {
      method: options.method || 'GET',
      headers: options.body ? { 'Content-Type': 'application/json' } : undefined,
      body: options.body ? JSON.stringify(options.body) : undefined,
      signal: options.signal,
    });
    const payload = await response.json().catch(() => ({ error: 'Réponse illisible du serveur' }));
    if (!response.ok) throw new Error(payload.error || `Erreur HTTP ${response.status}`);
    return payload;
  }
  private fund(path: string, options: RequestOptions & { method?: string; body?: unknown } = {}) {
    return this.request(
      `/api/portfolios/${encodeURIComponent(options.portfolioId ?? this.store.fundId() ?? '')}${path}`,
      options,
    );
  }
  private post(path: string, body: unknown, options?: RequestOptions) {
    return this.fund(path, { ...options, method: 'POST', body });
  }
  status() {
    return this.request('/api/copilot/status');
  }
  funds() {
    return this.request<PortfolioSummary[]>('/api/portfolios');
  }
  instruments(text: string, options?: RequestOptions) {
    return this.request(`/api/instruments?q=${encodeURIComponent(text)}`, options);
  }
  overview(options?: RequestOptions) {
    return this.fund('/overview', options);
  }
  exposure(type: string, value?: string | null, options?: RequestOptions) {
    return this.fund(
      `/exposure?type=${encodeURIComponent(type)}${value ? '&value=' + encodeURIComponent(value) : ''}`,
      options,
    );
  }
  mandate(options?: RequestOptions) {
    return this.fund('/mandate', options);
  }
  cockpit(overrides?: unknown, options?: RequestOptions) {
    return overrides
      ? this.post('/cockpit', { overrides }, options)
      : this.fund('/cockpit', options);
  }
  simulate(orders: unknown[], options?: RequestOptions) {
    return this.post('/simulation', { orders }, options);
  }
  check(orders: unknown[], overrides?: unknown, options?: RequestOptions) {
    return this.post('/compliance-check', { orders, overrides }, options);
  }
  capacity(orders: unknown[], overrides?: unknown, options?: RequestOptions) {
    return this.post('/capacity', { orders, overrides }, options);
  }
  draft(orders: unknown[], options?: RequestOptions) {
    return this.post('/order-drafts', { orders }, options);
  }
  scenarios(scenarios: unknown[], overrides?: unknown, options?: RequestOptions) {
    return this.post('/scenarios', { scenarios, overrides }, options);
  }
  quotes(options: RequestOptions = {}) {
    return this.request(
      `/api/market/quotes?portfolioId=${encodeURIComponent(options.portfolioId ?? this.store.fundId() ?? '')}`,
      options,
    );
  }
  riskLens(orders: unknown[] = [], options?: RequestOptions) {
    return this.post('/risk-lens', { orders }, options);
  }
  stressTest(orders: unknown[], scenario: string, scale: number, options?: RequestOptions) {
    return this.post('/stress-test', { orders, scenario, scale }, options);
  }
  opinion(orders: unknown[], settings: any, options?: RequestOptions) {
    return this.post(
      '/second-opinion',
      { orders, weights: settings.weights, mode: settings.mode, thresholds: settings.thresholds },
      options,
    );
  }
  recordDivergence(body: unknown, options?: RequestOptions) {
    return this.post('/second-opinion/divergence', body, options);
  }
  audit(params: Record<string, any> = {}, options?: RequestOptions) {
    const query = new URLSearchParams(Object.entries(params).filter(([, v]) => v)).toString();
    return this.request('/api/audit' + (query ? '?' + query : ''), options);
  }
  chat(conversationId: string, message: string, options: RequestOptions = {}) {
    return this.request<ChatResponse>('/api/chat', {
      ...options,
      method: 'POST',
      body: { conversationId, message, portfolioId: options.portfolioId ?? this.store.fundId() },
    });
  }
  command(conversationId: string, command: CapabilityCommand, options: RequestOptions = {}) {
    return this.request<ChatResponse>('/api/chat', {
      ...options,
      method: 'POST',
      body: {
        conversationId,
        message: command.capability,
        command,
        portfolioId: options.portfolioId ?? this.store.fundId(),
      },
    });
  }
}
