# Changelog

## Unreleased

- SALTO adopts the supplied branding and an Angular interface, preserving the eight console views while separating backend, frontend and tooling sources from generated files.
- The console adds sourced market updates, deterministic simulation controls, explicit opinion decisions, adjustable assistant layout, keyboard commands and validated browser preferences.
- Second opinions calculate four sourced layers from simulated holdings, expose coverage and bounded verified synthesis, and bind divergence decisions to server-issued evaluations in the audit chain.
- Copilot agents: questions are routed to compliance, quantitative risk, news and geopolitics, fundamentals or technicals agents (keywords first, a small model only when ambiguous); every agent reply is checked for figures and sources that its tools did not return, flagged passages are shown and can be re-verified once.
- Risk lens: volatility, historical and parametric VaR, CVaR, beta, maximum drawdown, correlations and four stress scenarios before and after a simulated reallocation, with the source and freshness of every price series, over HTTP, MCP and the copilot.
- Market data: daily prices, quotes, news and fundamentals from Yahoo, Stooq, Finnhub and GDELT with automatic fallback to the demo dataset, a LIVE, STALE or DEMO status on every figure, provider status, a coverage probe and a live quote stream for each fund.
- Copilot requests go through an orchestrator: capability commands run without a model call, free text goes to a compliance agent with call budgets, and every answer shows its route and cost.
- Operations console: six views (portfolio, mandate cockpit, simulator, scenario comparator, mandate sandbox, audit journal), fund switcher, copilot docked beside the views, light and dark themes, charts in SVG, strict content security policy and bundled fonts.
- Pre-trade journal: every simulation, check, maximum size search, scenario comparison and order draft is recorded with its verdict in an embedded database, with a tamper-evident hash chain, filters and CSV or JSON export.
- Scenario comparison: up to four what-if reallocations side by side with tracking error, active share, carbon intensity, largest issuer, cash, turnover and mandate verdict.
- Three demo funds with their own benchmark and mandate, fund list and instrument search endpoints, benchmark sector breakdown in the portfolio overview.
- Mandate cockpit with gauges and issuer headroom, maximum compliant size search for rejected reallocations, UCITS 5/10/40 and sector deviation rules, and a what-if sandbox for mandate limits.

## 0.1.0

- Pre-trade copilot POC: fund look-through exposure, what-if simulation with tracking error and active share, pre-trade compliance (exclusions, Russia sanctions, 10% issuer limit, carbon intensity), order drafts, Spring AI tools exposed to Claude and over MCP, chat UI with widgets.
