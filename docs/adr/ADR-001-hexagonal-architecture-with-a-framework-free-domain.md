# ADR-001 Hexagonal architecture with a framework-free domain

Status: Accepted

## Context
The copilot computes financial results (look-through exposure, drift, tracking error) and legal outcomes (pre-trade approval). These calculations must be testable in isolation, auditable, and reusable from several entry points: a chat assistant driven by a language model, an MCP server, and a plain HTTP API. Data sources (positions, benchmark, fund compositions, ESG data) are mocked today and will be replaced by real systems later.

## Decision
The code is split into three layers with dependencies pointing inward only:
- `domain`: plain Java 21 (records, sealed types, BigDecimal). It holds the model, the calculation engines, the compliance rules and the outbound ports (`InstrumentCatalog`, `PortfolioRepository`, `BenchmarkRepository`, `MandateRepository`). No Spring, no Jackson, no Spring AI.
- `application`: use cases (inbound ports) and their services. It translates loosely typed requests into domain objects, resolves instruments and orchestrates the engines. Plain Java as well; wiring happens in infrastructure.
- `infrastructure`: Spring Boot adapters. Inbound: HTTP controllers, Spring AI tools, MCP server registration. Outbound: in-memory demo dataset implementing the domain ports.

The rules are enforced by an automated architecture test that fails the build when `domain` or `application` import a framework package or when `domain` depends on `application` or `infrastructure`.

## Consequences
- Engines and rules are unit tested without a Spring context; tests run in milliseconds.
- Replacing the demo dataset with real sources only touches outbound adapters.
- Some mapping code is needed between domain objects and the JSON views served to the UI and the model.

## Alternatives considered
- Layered Spring application with services annotated `@Service`: faster to write, but couples the calculation core to the framework and to the language model integration.
- Putting calculations behind the language model (prompted reasoning): rejected, results would be neither deterministic nor auditable.
