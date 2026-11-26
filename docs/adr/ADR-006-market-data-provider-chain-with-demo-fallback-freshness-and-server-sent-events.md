# ADR-006 Market data provider chain with demo fallback, freshness and server-sent events

Status: Accepted

## Context
Risk, news, fundamental and technical analyses need daily prices, quotes, news and fundamentals. Free providers differ in coverage: Finnhub's free tier covers US listings and general market news, while the funds hold European listings; keyless sources (Yahoo chart data, Stooq daily files, the GDELT news index) are useful but unofficial or unstable. A demonstration must never fail because a provider is down, a quota is spent or the network is missing, and a figure must never be shown without saying where it comes from and how old it is.

## Decision
- A domain port `MarketDataProvider` returns sourced data (provider, live or demo, as-of time) for four kinds of data: quotes, daily closes, news and fundamentals. Absence of coverage is an empty result, failure is an exception.
- The application `MarketDataService` asks providers in a configured order per kind and always ends with the demo provider. A provider is skipped when not configured, when its token bucket is empty, when it fails or when it has no data. Results are cached per kind with a time to live.
- Freshness is computed by the application from the provenance and a staleness policy: LIVE, STALE (older than the threshold of its kind) or DEMO.
- Default chains: daily closes and quotes from Yahoo chart data, then Stooq, then demo; news from Finnhub general news and GDELT, then demo; fundamentals from Finnhub basic financials, then demo. A probe command reports the real coverage of each provider for the funds' instruments.
- Quote updates reach the console through a domain-level event published by a port; the infrastructure adapter pushes them with server-sent events on the application origin.

## Consequences
- The demo always works and every figure carries its provider and freshness.
- Coverage gaps of free tiers are visible (probe, status endpoint) instead of hidden.
- More moving parts: provider adapters must be kept in line with external formats, and their tests rely on recorded payloads.
- Server-sent events are one-way and simple; they need a bounded subscriber registry and reconnect logic in the browser.

## Alternatives considered
- A single paid provider: best quality but out of budget for the proof of concept.
- Calling providers from the browser: would expose keys and break the content security policy.
- WebSockets: two-way channel not needed; heavier than server-sent events.
