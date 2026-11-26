# SALTO decision-support console

The French SALTO console uses Angular components while preserving the existing eight-view organization: Portfolio, Markets, Mandate cockpit, Simulator, Comparator, Mandate, Audit journal and Settings. The supplied SALTO logos identify the application; fonts and assets remain bundled and requests remain on the same origin. No real order is transmitted.

## Markets and alerts

The Markets view receives the server's quote stream without reloading the page. Provider, source time and freshness describe the underlying evidence; connection status describes only the connection. A connected stream does not turn DEMO or STALE evidence into live data.

Source preferences control the visible quote rows and source detail, not credentials, provider ordering or cache policy. Panel-level quality remains visible when a filter excludes all quotes. Fallback refresh can be set to 30, 60, 120 or 300 seconds; it does not change the server's streaming cadence or upstream provider quotas.

The session alert feed records observed connection, data-quality and simulation events, deduplicates repeats and retains at most 100 entries. It is not the audit ledger or a stream of investment recommendations. Subscriptions, timers and requests are released when the relevant view is replaced.

## Simulation and second opinion

Order-size, stress-intensity and hypothetical issuer-limit controls wait 300 milliseconds after changes before requesting deterministic server calculations. Superseded responses cannot replace the latest scenario. Failed recalculation leaves older results marked obsolete and prevents their use to authorize a draft.

Hypothetical limits are a labelled sandbox. The actual mandate remains authoritative for order drafts and second opinions. Draft preparation still performs its server-side compliance check.

Stress intensity scales an existing named sector-shock scenario between zero and two. The server applies the same assumptions to before/after look-through exposures; cash has no sector shock. Fractions use the existing six-decimal rounding (`Math.round(value * 1e6) / 1e6`). EUR amounts use the existing Money rounding to two decimals (HALF_EVEN), calculated from the unrounded return before final rounding. These are hypothetical scenario results, not forecasts.

Risk confidence selects existing 95 or 99 percent results. The one/ten-day horizon applies only to parametric VaR; historical VaR and CVaR remain one-day. Missing observations are shown explicitly rather than replaced with an invented zero.

**Demander un second avis** is an explicit action. Polling, sliders and keyboard commands never request synthesis. The result shows four layers, source quality, verification and actual execution usage. Changing its scenario or opinion settings invalidates the displayed reference for decision recording. A divergent decision requires a declared manager, an explicit proceed/abandon choice and a justification. Success is shown only after the server accepts the record; a failed attempt can be retried. Manager identity remains self-reported in this unauthenticated demonstration application.

## Workspace and keyboard

The Copilot control restores a hidden assistant. Its header controls hide or collapse the panel while keeping the current conversation. Its labelled width control supports pointer and keyboard adjustment; smaller screens use the available viewport width.

On smaller screens, the expanded assistant is a modal panel: background controls are inactive, keyboard focus remains inside it, and Escape hides it and restores focus to the Copilot control. Collapsing it reserves a bottom row so the remaining workspace stays accessible.

Ctrl/Cmd+K opens **Commandes rapides**. Search or keyboard selection chooses an existing direct capability. Escape closes the dialog and restores focus. Number keys select available quick actions outside editable controls and dialogs. Unsupported numbers do nothing. These actions retain zero-model execution even when free-text chat has a configured model.

## Browser preferences

Settings persist only validated presentation and default-analysis choices: assistant layout, supported risk display parameters, stress defaults, opinion weights/mode, source display and fallback refresh. Opinion weights must total 100. Invalid form values preserve the last valid configuration. Reset restores defaults; corrupt, obsolete or unavailable browser storage falls back safely.

Preferences do not contain API keys, conversations, orders, opinion references, manager identities, decisions or justifications. They are local to the browser, not synchronized accounts. They never replace provider provenance or mandate policy.

## Verification scope

The browser suite checks real rendered controls, delayed/error responses, stream teardown, keyboard use, storage failure and supported viewport widths of 375, 768, 1024 and 1440 pixels. Automated accessibility checks cover the loaded Markets, Settings and Simulator views in light/dark themes and the open command palette. Migration checks cover the supplied SALTO logos, Angular navigation and the packaged application's content security policy. A real packaged-app scenario requests an offline opinion and records its justified decision in an isolated audit database. This scoped verification is not a universal accessibility certification or a live-provider performance benchmark.

## Local development

Use Node 24 LTS (24.15 or newer within 24.x), JDK 21, Maven 3.9 and Python 3.10 or later. From the repository root, `npm run setup` installs the locked frontend dependencies, `npm run build` compiles Angular and packages the backend, and `npm start` serves the complete application at http://localhost:8080. `JAVA_HOME` selects JDK 21; `MAVEN_CMD` optionally selects a Maven executable outside `PATH`.

For live frontend editing, keep the backend running and run `npm run dev` in a second terminal. Open http://127.0.0.1:4200; the development server forwards `/api` requests and quote streams to port 8080. Validate production packaging with a fresh build and `npm test`, which runs architecture, Java and browser checks. Browser verification requires installed Chromium or `PLAYWRIGHT_CHANNEL=msedge` for an installed Edge.

Feature components and templates live together in `frontend/src/app/features/`; API transport and state live in `core/`, reusable presentation in `shared/`, and shell/assistant code in `layout/`. Backend code and tests live under `backend/`. Root commands delegate to `tools/`, and `SALTO.code-workspace` presents maintained sources without generated bundles, dependencies, caches or local records. The start command deliberately keeps the repository root as the working directory so existing `data/audit` files remain in use after the backend relocation.
