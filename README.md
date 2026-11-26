# SALTO

Operations console and conversational copilot for portfolio managers: real exposure with fund look-through, what-if simulation on an immutable shadow portfolio, pre-trade compliance with a rule engine, mandate cockpit with limit headroom, largest compliant size search, side-by-side scenario comparison, a what-if sandbox for mandate limits, an audit journal, and order drafts for the dealing desk.

The language model (Anthropic Claude through Spring AI) only orchestrates: it turns intents into tool calls and explains the results. Every figure and every verdict is computed by the Java core.

The bundled portfolios, positions and mandates are fictitious. The three demo funds model SRI, UCITS core and climate transition mandates with roughly EUR 100 million each. Optional market providers can supply live data, which the console labels with its source and freshness.

## Try the pre-trade demo

Run SALTO with `MARKET_LIVE_ENABLED=false` for repeatable results. The demo works without API keys.

1. Select the SRI demo fund in the top bar. In Simulator, enter a EUR 5 million sale of TotalEnergies and a EUR 5 million purchase of ASML.
2. Inspect the rejected verdict. The direct ASML position plus its indirect exposure through ETFs puts the issuer at 12.62%, above the 10% limit. Inspect the largest compliant size of EUR 2.38 million.
3. Reduce the swap to EUR 2 million. The engine approves it at 9.62% issuer exposure. Prepare a dealing-desk draft and inspect the resulting record in the audit journal.

SALTO is an independent portfolio project. Drafts stay inside the application. See the [full demo script](docs/demo-script.md), [architecture](docs/architecture.md), and [second-opinion methodology](docs/second-opinion.md).

## Console

The page at http://localhost:8080 has eight views and the copilot docked on the right. The fund switcher in the top bar changes the active fund everywhere. SALTO keeps the established screen organization and uses the supplied wordmark and compact logo.

| View | What it shows |
| --- | --- |
| Portfolio | Assets, cash, tracking error, active share, sector split against the benchmark, an exposure explorer that traces a line back to the funds it comes through, positions |
| Mandate cockpit | One gauge per limit (OK, to watch from 90 %, breach), remaining headroom per issuer, sector gaps against the allowed band |
| Simulator | Debounced order and hypothetical-limit controls, server-calculated risk and stress, explicit second opinion and justified divergence decisions; order drafts remain governed by the actual mandate |
| Comparator | Up to four reallocations side by side with tracking error, carbon, turnover and verdict |
| Mandate | The rules and their editable limits. Moving a limit starts the what-if sandbox: hypothetical, never persisted, never used for order drafts |
| Audit journal | Every action with its verdict, filters, integrity status and CSV or JSON export |
| Markets | Sourced quotes updated without reload, connection status and bounded session alerts |
| Settings | Browser-local assistant layout, supported risk display choices, opinion defaults, source display and fallback refresh |

The console uses standalone Angular components and hash-based routing. Its compiled assets, supplied logos and bundled IBM Plex Sans fonts (SIL Open Font License) are served by the Java application on the same origin. The packaged application retains a strict content security policy and loads no third-party runtime assets.

Quick actions always use deterministic commands, even with a model configured. Use Ctrl/Cmd+K for the command palette or number shortcuts outside editable fields. The assistant can be hidden, collapsed and resized without losing its current conversation. See [console controls and limits](docs/console.md).

## Run

Requirements: Node 24 LTS (24.15 or newer within the 24.x series; recommended 24.19), npm, JDK 21, Maven 3.9 and Python 3.10 or later. Set `JAVA_HOME` to JDK 21 and make `mvn`, `node`, `npm` and `python` available on `PATH`. `MAVEN_CMD` can optionally point to a Maven executable when it is not on `PATH`. Other supported Node versions are listed in `frontend/package.json`.

Run these commands from the repository root:

```bash
npm run setup
npm run build
npm start
```

`setup` installs the exact frontend lockfile with `npm --prefix frontend ci`. `build` compiles Angular, then cleans and packages the Java application with Maven; it does not run the verification suites. `start` runs the resulting JAR with the repository root as its working directory, preserving the existing `data/audit` location. The packaged application needs only Java at runtime, without a Node server.

Open http://localhost:8080. The server listens on 127.0.0.1 by default (`SERVER_ADDRESS`, `PORT` to change). `ANTHROPIC_API_KEY` is optional: without it, demonstrations call the Java API directly and second opinions use deterministic explanations. The model is configurable with `ANTHROPIC_MODEL` (default `claude-sonnet-4-5`). Copilot budgets per request: `COPILOT_MAX_MODEL_CALLS` (default 4) and `COPILOT_MAX_TOOL_CALLS` (default 8). Keys are read from the environment only; never write them in `backend/src/main/resources/application.yml`.

For frontend development, leave the backend running with `npm start`, open a second terminal at the repository root and run `npm run dev`. Angular serves the frontend at http://127.0.0.1:4200 and proxies `/api` requests, including quote streams, to the backend at http://127.0.0.1:8080. Rebuild the packaged application before verifying its production content security policy or distributing the JAR.

Market data: `FINNHUB_API_KEY` (optional, news and US fundamentals), `MARKET_LIVE_ENABLED=false` to stay on the demo dataset, `MARKET_STREAM_REFRESH_MILLIS` (default 30000). Every figure carries its provider and a LIVE, STALE or DEMO status; when no live provider answers, the demo dataset does. Check what the free providers really cover for the funds with `mvn -f backend/pom.xml -q compile exec:java -Dexec.mainClass=com.amundi.foa.pretrade.infrastructure.marketdata.providers.MarketProviderProbe`.

## Test

GitHub Actions runs the full verification suite and smoke-tests the Docker image. The root [Render Blueprint](render.yaml) uses one free Docker web service. The public demo uses fictional market data and a shared, temporary audit journal that resets on restart. Visitors should use fictional inputs only. The public deployment runs without AI credentials and with the MCP server disabled. Free instances can take about a minute to wake after inactivity.

```bash
npm test
```

This command rebuilds Angular, checks frontend architecture and repository hygiene, runs the Java tests with a clean Maven package, then executes the browser journeys against that package. Unit tests cover the domain engines and rules, use case tests run on a small fixture market, scenario tests pin the demo verdicts on the demo dataset, web slice tests cover the HTTP API, and architecture tests enforce the Java and Angular dependency boundaries.

Before the first browser run, install Chromium or select an installed Edge:

```bash
npm --prefix frontend exec -- playwright install chromium
```

To use Edge instead, set `PLAYWRIGHT_CHANNEL=msedge` (PowerShell: `$env:PLAYWRIGHT_CHANNEL='msedge'`). The browser suite starts and stops its own loopback application with demo providers and an isolated in-memory audit, leaving persisted user data untouched. Browser checks include keyboard use, response races, settings persistence, automated accessibility, the SALTO logos, real Angular routing and an offline opinion-to-audit flow.

For focused checks after a successful build, use `npm run test:architecture` or `npm run test:browser`. Java-only checks use `mvn -f backend/pom.xml test` and still require the compiled frontend because static-asset tests inspect the packaged resources. Use `npm test` for complete verification.

## Tools exposed to the model

| Tool | Purpose |
| --- | --- |
| `get_portfolio_overview` | Holdings, weights vs benchmark, cash, tracking error, active share |
| `look_through_exposure` | Exposure to a country, sector, currency or issuer including fund constituents, or a full breakdown |
| `simulate_portfolio_impact` | Applies virtual orders to a shadow portfolio; drift, tracking error and active share before/after |
| `check_pretrade_compliance` | Mandate rules on the shadow portfolio: APPROVED or REJECTED with one justification per rule |
| `prepare_order_draft` | Draft for the dealing desk, refused unless compliance approves |
| `find_max_compliant_size` | Largest compliant version of a rejected reallocation, rounded down to 1,000 EUR |
| `get_mandate_cockpit` | Gauges, issuer headroom and sector gaps against the mandate |
| `compare_scenarios` | Up to four reallocations side by side with verdicts |

`check_pretrade_compliance`, `find_max_compliant_size` and `get_mandate_cockpit` accept `limitOverrides` for what-if questions such as "what if the issuer limit were 15 %". Order drafts always use the real mandate.

The same tools are served to any MCP client over SSE at `http://localhost:8080/sse`. For example, with Claude Desktop:

```json
{ "mcpServers": { "foa-pretrade": { "command": "npx", "args": ["-y", "mcp-remote", "http://localhost:8080/sse"] } } }
```

## HTTP API

| Method | Path | Body |
| --- | --- | --- |
| GET | `/api/portfolios` | fund list |
| GET | `/api/instruments?q=asml` | instrument search (20 results at most) |
| GET | `/api/portfolios/{id}/overview` | |
| GET | `/api/portfolios/{id}/exposure?type=SECTOR&value=ENERGY` | omit `value` for a breakdown |
| GET | `/api/portfolios/{id}/mandate` | rules and editable limits |
| GET, POST | `/api/portfolios/{id}/cockpit` | POST body `{"overrides":{"issuerLimit":15}}` for the sandbox |
| POST | `/api/portfolios/{id}/simulation` | `{"orders":[{"side":"SELL","instrument":"TotalEnergies","amountEur":5000000}]}` |
| POST | `/api/portfolios/{id}/compliance-check` | same, optional `overrides` |
| POST | `/api/portfolios/{id}/capacity` | same, optional `overrides` |
| POST | `/api/portfolios/{id}/scenarios` | `{"scenarios":[{"name":"A","orders":[...]}],"overrides":{}}` |
| POST | `/api/portfolios/{id}/order-drafts` | orders only, always checked on the real mandate |
| GET | `/api/audit?portfolioId=&action=&limit=100` | journal, integrity status |
| GET | `/api/audit/export?format=csv` | download, CSV or JSON, up to 5,000 entries |
| GET | `/api/market/quotes?portfolioId=` | quote board of a fund: price, provider, freshness, change since last refresh |
| GET | `/api/market/stream?portfolioId=` | server-sent events (`quotes`) with the same board every refresh |
| GET | `/api/market/history?instrument=ASML.AS&days=260` | daily closes; also `/news?instrument=&days=7`, `/fundamentals?instrument=` |
| POST | `/api/portfolios/{id}/risk-lens` | optional `{"orders":[...]}`; volatility, VaR, CVaR, beta, drawdown, stress losses before and after, with price sources |
| POST | `/api/portfolios/{id}/stress-test` | `{"orders":[],"scenario":"EQUITIES_DOWN_20PCT","scale":1}`; existing named stress assumptions at intensity 0–2, before/after return fractions and EUR amounts |
| POST | `/api/portfolios/{id}/second-opinion` | optional public `orders`, complete `weights:{quantRisk,news,fundamentals,technicals}`, complete `thresholds:{favorableMin,unfavorableMax}`, and `mode:"FAST"` or `"DEEP"`; calculated layers, source provenance, synthesis trace and server opinion reference |
| POST | `/api/portfolios/{id}/second-opinion/divergence` | `{"opinionId":"<returned reference>","managerId":"...","proceed":true,"justification":"..."}`; records a divergent decision with server-owned provenance |
| GET | `/api/market/status` | providers: configured, last outcome, last success |
| POST | `/api/chat` | `{"conversationId":"abc","message":"...","portfolioId":"AMUNDI-EUR-ISR"}`; add `"command":{"capability":"get_mandate_cockpit","arguments":{}}` to run one capability directly without the model. The answer holds `reply`, `widgets`, `trace` (route, agent, capabilities, model calls, tokens, duration), `answerId` and `verification` (numbers checked, flags of numbers or providers not found in the tool results). Send `{"conversationId":"abc","reverify":"<answerId>"}` to re-verify a flagged answer once |
| GET | `/api/copilot/status` | |

Second opinions use the existing risk and market analyses on the simulated portfolio. Empty orders evaluate the baseline. Without an AI key, the explanation is deterministic and reports zero model calls. With a key, one tool-free synthesis call is checked against the calculated evidence; invalid text, failures or timeouts fall back explicitly. Fast and Deep have 15/45-second local deadlines and 40k/120k input-token ceilings. These are controls, not a measured live-provider performance guarantee. See [the scoring formulas, coverage and governance limits](docs/second-opinion.md).

For example, a second-opinion request can use:

```json
{"orders":[{"side":"SELL","instrument":"TotalEnergies","amountEur":1000000}],"weights":{"quantRisk":35,"news":25,"fundamentals":25,"technicals":15},"thresholds":{"favorableMin":65,"unfavorableMax":40},"mode":"FAST"}
```

Decisions require the returned opinion reference, the same portfolio and an actual divergence. Client-provided hashes or model metadata cannot establish provenance. References expire after 30 minutes, are consumed after a successful decision, and do not survive restart; at most 500 are retained. Manager identifiers are self-reported because the POC has no authentication.

## Audit journal

Each simulation, compliance check, maximum size search, scenario comparison and order draft (or refusal) is recorded with its verdict. Entries are stored in an embedded H2 file (`./data/audit`) and chained by SHA-256, so an altered or removed entry is reported by the integrity status. The journal keeps the 5,000 most recent entries.

| Property | Default | Meaning |
| --- | --- | --- |
| `AUDIT_ENABLED` | `true` | switch the journal off |
| `AUDIT_URL` | `jdbc:h2:file:./data/audit;DB_CLOSE_DELAY=-1` | database location; if it cannot be opened (for example locked by another instance) the journal falls back to memory and says so |

Limits of the demo: there is no authentication, so entries have no user; the hash chain shows tampering but cannot prevent a full rewrite by someone with file access. See `docs/adr/ADR-004-audit-trail-behind-a-port-with-embedded-h2.md`.

## Architecture

The repository separates maintained code from dependencies, generated bundles and local data:

| Path | Responsibility |
| --- | --- |
| `backend/src/main/java/` | Java domain, application use cases and infrastructure adapters |
| `backend/src/main/resources/` | Server configuration and application resources |
| `backend/src/test/` | Java behavior, HTTP and architecture tests |
| `backend/pom.xml` | Java dependencies and packaging of the compiled Angular frontend |
| `frontend/src/app/features/` | Eight feature folders, each owning its component and HTML template |
| `frontend/src/app/core/` | API transport and DTOs, portfolio state, preferences, alerts and direct-command definitions |
| `frontend/src/app/layout/` | Application shell, assistant and command palette |
| `frontend/src/app/shared/` | Reusable presentation, charts, formatting and order editor |
| `frontend/public/` | The original SALTO logos under `brand/` and bundled fonts |
| `frontend/e2e/` | Browser journeys and isolated test-server launcher |
| `frontend/angular.json`, `frontend/package*.json` | Angular build configuration, exact dependencies and lockfile |
| `tools/` | Portable build, launch and verification commands |
| `docs/` | Architecture, decisions, behavior and usage guides |

Open `SALTO.code-workspace` for a source-focused editor tree. Generated directories such as `frontend/node_modules`, `frontend/dist`, `frontend/test-results` and `backend/target`, along with IDE metadata, caches and local-only records, are excluded from the normal editor view and Git. Maintained source, manifests, the frontend lockfile and tests remain visible and committable. The hidden `data/` directory is persistent runtime data; cleaning or rebuilding the application must not remove it.

Within the Java module, dependencies retain their existing direction:

```
domain          plain Java: model, look-through, simulation, compliance (Specification pattern), capacity search, scenarios, audit entries, order drafts, ports
application     use cases, instrument resolution, input validation, audit recorder
infrastructure  Spring Boot: HTTP API, Spring AI tools + chat, MCP server, in-memory demo dataset, JDBC audit adapter, compiled frontend serving
```

Angular features depend on shared presentation and core services; core and shared code do not import features. Components render server-owned results and release their requests, timers and streams on navigation. Financial calculations and authorization of drafts remain in Java. See [the architecture](docs/architecture.md), the decisions in `docs/adr/` and [the demo walkthrough](docs/demo-script.md).
