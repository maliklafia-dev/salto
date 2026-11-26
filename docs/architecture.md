# Architecture

## Layers

```
            ┌─────────────── infrastructure (Spring Boot) ────────────────┐
 Browser ──►│ static UI ─► PortfolioController / ChatController            │
            │                         │              │                     │
 MCP client►│ MCP server (SSE) ─► CopilotTools (@Tool) ◄─ SpringAiAgentRuntime ◄──► Claude
            │                         │                                     │
            │                 PreTradeViewMapper (JSON views = UI widgets)  │
            └─────────────────────────┼─────────────────────────────────────┘
                     application      ▼
            PortfolioQueryService, PreTradeService, MandateService, CapacityService, ScenarioComparisonService,
            PortfolioCatalogService, AuditTrail + AuditService, InstrumentResolver, OrderRequestTranslator
            CopilotOrchestrator + CapabilityRegistry (ports: CapabilityExecutor, AgentRuntime)
                     domain           ▼
            LookThroughEngine · SimulationEngine (+ RiskModel) · ComplianceEngine (+ rules) · CapacityEngine · ScenarioAnalyzer
            OrderDraftFactory · AuditEntry (hash chain)
            ports: InstrumentCatalog, PortfolioRepository, BenchmarkRepository, MandateRepository, AuditLog
                                      ▲
            InMemoryMarketData (demo dataset) implements the market ports
            JdbcAuditLog (embedded H2) and InMemoryAuditLog implement AuditLog
```

Dependencies point inward. `domain` and `application` contain no framework code; `PreTradeConfiguration` wires them. `HexagonalArchitectureTest` fails the build if this rule is broken.

## Key flows

**Look-through.** Each fund position is replaced by its constituents, recursively up to depth 3, weighted by the position weight. Every line remembers the fund it comes through. Exposure, drift and compliance all consume this same view.

**What-if simulation.** `Portfolio.apply(orders)` returns a new immutable shadow portfolio: sells first, then buys funded by cash; overselling or insufficient cash fails fast. The engine compares look-through weights with the benchmark before and after and computes the ex-ante tracking error `sqrt(aᵀΣa)` (Σ from a sector-correlation risk model) and the active share `½ Σ|a|`.

**Pre-trade compliance.** A `Mandate` is a list of `ComplianceRule`s, each a `Specification<ComplianceContext>` that also explains its verdict. Exclusion criteria compose instrument specifications (`involvedIn(THERMAL_COAL).or(...)`, `domiciledIn("RU")`). The demo mandate holds four rules: normative exclusions, Russia sanctions, 10% per issuer (look-through), carbon intensity at or below the benchmark. The report is APPROVED only when every rule passes.

**Mandate cockpit and sandbox.** Every rule can expose editable parameters (issuer limit, carbon ceiling, sector band, aggregate of large exposures) and a gauge: current value against limit, OK below 90 %, WATCH from 90 %, BREACH above. `Mandate.withOverrides` returns a new mandate with bounded changes and leaves the real one untouched; order drafts never receive overrides.

**Largest compliant size.** `CapacityEngine` scales the requested orders between 0 and a ceiling set by holdings and cash, scans a 24 point grid, then bisects around the largest approved point in units of 1,000 EUR. It stops after 60 compliance evaluations and also reports the violations of the requested size. A portfolio already in breach on a rule the orders cannot fix gets no compliant size.

**Scenario comparison.** `ScenarioAnalyzer` runs simulation and compliance for each scenario (1 to 4) and returns tracking error, active share, carbon intensity, largest issuer, cash and turnover; an unexecutable scenario is returned as data with its reason, not as an error.

**Audit journal.** `AuditTrail` records one entry per use case call and never throws: a store failure is logged for the operator and the caller is unaffected. Entries carry the SHA-256 of their content chained to the previous entry, verified on every read. The embedded H2 file is created by `AuditConfiguration`, which falls back to memory if it cannot be opened (ADR-004).

**Order draft.** Preparing a draft re-runs the compliance check on the exact orders and refuses a rejected reallocation. Quantities are whole shares at the reference price; a limit price is kept when given. Nothing is sent to an order management system.

**Copilot interaction layer.** Every chat request goes through `CopilotOrchestrator` (ADR-005). A request that names a capability and its arguments (the `command` field of the chat API, used by clients that already know what to run) runs that capability directly through the same tool callback the model would use: same parsing, validation and widgets, and no model call. Free text goes to a sub-agent; today the compliance agent, which owns the eight pre-trade capabilities. The `CapabilityRegistry` is built from the tool classes and also feeds the MCP server, so chat, direct commands and MCP clients share one contract. Tool definitions and schemas are computed once at startup; each request only binds them to its own tool instance. A fund named in command arguments is always replaced by the fund the request was validated for.

**Agents and routing.** Five agents own their tools: compliance (the eight pre-trade tools), quantitative risk (`get_risk_lens`), news and geopolitics (`get_news`), fundamentals (`get_fundamentals`, with sector medians) and technicals (`get_technical_indicators`: 50 and 200 day averages, 14 day Wilder RSI, 3 and 12 month momentum). `AgentRouter` scores French and English keywords per agent (domain words weigh 2, generic trade words 1); a clear winner is used with no model call, a tie or no match asks a small routing model (`COPILOT_ROUTER_MODEL`, default `claude-haiku-4-5`) to name one declared agent, otherwise the compliance agent answers (ADR-008).

**Fidelity verification.** `FidelityVerifier` checks every agent reply against the data of its tool results: each number written must match a tool value within the rounding written, directly, as a percent of a fraction or in thousands or millions of an amount (dates, years, integers below 10, windows such as "200 jours" and VaR confidence levels are skipped), and each provider named must appear in the results. The reply carries the verification and its flags; a flagged reply can be re-verified once through the chat API (`"reverify": "<answerId>"`), which reruns the same agent with the flagged passages.

**Agent runtime and budgets.** `SpringAiAgentRuntime` runs a user-controlled tool loop: each model call and each tool call is counted by an `AgentBudgetMeter` (defaults 4 model calls and 8 tool calls, `copilot.budget.*`). When a limit is reached the loop stops and the widgets gathered so far are returned with an explicit message. Each tool result is captured by a `WidgetCollector` and returned to the UI as a typed widget, so numbers on screen always come from the backend; business errors are returned to the model as messages so it can explain or correct them.

**Execution trace.** Every answer carries a trace: route (direct or agent), agent, capabilities called, model calls, input and output tokens when the provider reports them, duration and outcome. The trace never contains the message text or keys. The console shows it under each answer.

**Market data.** `MarketDataService` (ADR-006) asks providers in order for each kind of data and always ends with the deterministic demo provider: daily closes and quotes from Yahoo chart data then Stooq, news from Finnhub general news then GDELT, fundamentals from Finnhub. A provider is skipped when it has no key, its token bucket is empty, it fails, or it has no data. Every result is `Sourced`: provider, as-of time and freshness (LIVE, STALE beyond 15 minutes for quotes, 3 days for daily prices, 24 hours for news, 7 days for fundamentals, or DEMO). Results are cached per kind. `QuoteBoardRefresher` publishes the quote board of each watched fund every 30 seconds through `MarketEventPublisher`; `MarketStreamHub` pushes it to at most 20 browsers with server-sent events (`/api/market/stream`).

**Risk lens.** `RiskLensService` (ADR-007) aligns one year of sourced daily closes of the holdings and benchmark constituents on their common dates (at least 60, otherwise INSUFFICIENT_DATA), weights simple returns by market value (cash returns zero) and computes, before and after the proposed orders: annualised volatility, historical VaR and CVaR at 95 and 99 percent (empirical quantile with linear interpolation), parametric VaR (zero mean, 1 and 10 days), beta, maximum drawdown, correlations of the ten largest holdings and stress losses. Stress results are changes in value (negative for a loss) from sector shocks on look-through weights: rates +100 bp (financials +3 %, real estate -8 %, utilities -5 %, technology -6 %, others -2 %), oil +30 % (energy +12 %, materials +2 %, industrials -3 %, consumer discretionary -4 %, others -1 %), equities -20 % (all -20 %), European energy shock (energy +8 %, utilities -10 %, materials -8 %, industrials -6 %, consumer discretionary -5 %, others -3 %). The report lists the provider and freshness of every series and an overall data quality: LIVE, DEMO, or MIXED when real and demo prices are combined (indicative only). Figures are rounded to six decimals. The `get_risk_lens` capability belongs to the quantitative risk agent and is also exposed over MCP and as a direct command.

**Second opinion and governance.** `OpinionEvidenceService` reuses immutable simulation, the risk lens, market insights and compliance to collect actual evidence. Plain-Java `OpinionScoring` applies the documented demonstration heuristics; `SecondOpinionService` assembles the four weighted layers and their sources. The defaults are 35/25/25/15 percent, with FAVORABLE at 65 or above and UNFAVORABLE below 40. These are relative indicators, not calibrated predictions. See [the reproducible methodology](second-opinion.md).

The application calls a narrow `OpinionSynthesis` port. `SpringAiOpinionSynthesis` makes at most one tool-free, memory-free call, with bounded workers, prompt size, output and remaining request time. The service applies `FidelityVerifier` plus conservative checks on protected categories and execution instructions, suppressing flagged prose. This is not a general semantic proof; structured results remain authoritative. Offline, failure and timeout outcomes retain an explicit deterministic fallback. Fast/Deep allow 15/45 seconds, up to 6/12 logical model calls and 40k/120k input tokens; the implementation need not consume those maxima. Live latency targets remain to be measured separately.

Server-issued opinion references bind a decision to an immutable evaluation and input/evidence hash. The application retains at most 500 references for 30 minutes and consumes one only after a successful audit append. The same-portfolio and actual-divergence checks precede `DIVERGENCE_DECISION`; client hashes are not trusted. Required provenance must fit the audit entry without truncation. Audit persistence is unchanged, and no opinion modifies the mandate or order-draft authorization. Manager identity remains self-reported in this unauthenticated POC.

## Console and browser security

SALTO's Angular frontend is compiled and served by Spring Boot from the same origin as the API. Angular templates render server text through safe text bindings, and `SecurityHeadersFilter` sends a content security policy limited to the application origin, `nosniff`, `no-referrer` and `DENY` framing on every response. Feature styles are composed into external production CSS, and critical CSS inlining is disabled so the application does not require unrestricted inline styles or scripts.

The dynamic console behavior from ADR-010 is preserved by Angular component/service lifecycles (ADR-011): views explicitly tear down requests, timers and subscriptions. Request revisions bind responses to the selected fund and scenario. Market panels use the same-origin quote stream, preserve source timestamps and quality labels, and maintain a bounded session alert feed separate from the audit ledger. Versioned browser preferences contain presentation and supported analysis defaults only. Quick questions use explicit capability commands with no model calls; second-opinion synthesis requires an explicit action. A lightweight additive stress query reuses the existing named sector shocks against immutable before/after exposures, without duplicating financial calculations in the browser or altering compliance authority.

## Repository and frontend boundaries

`backend/` owns the Java application and its tests; `frontend/` owns Angular sources, assets, dependencies and browser journeys; `tools/` owns portable build/test orchestration; `docs/` owns maintained documentation. Build output and local development artifacts are not application source and are excluded from Git and the supported editor view.

The Angular shell coordinates navigation, portfolio selection and assistant layout. Feature directories contain their route components, templates, styles and local tests. `core` owns typed API access and cross-feature state such as validated preferences and bounded alerts. `shared` owns reusable presentation and formatting only; it does not import feature implementations or calculate financial results. Feature-specific state remains within its feature, and features do not import one another's private components. The application has one active frontend, with no embedded legacy DOM renderer.

The root build command compiles the Angular application before packaging its output into the backend's static resources. Browser journeys test this packaged same-origin application, with isolated data and provider configuration. A backend-only Maven test is not a substitute for the complete application build and browser verification.

## Assumptions of the POC

- Prices are in EUR, no FX, no transaction costs.
- The risk model uses instrument volatilities with constant correlations (0.75 within a sector, 0.45 across sectors).
- The carbon rule compares the weighted average carbon intensity (tCO2e per M EUR revenue) of invested assets.
- The issuer limit is applied on look-through weights, stricter than the direct-holding UCITS ratio.
