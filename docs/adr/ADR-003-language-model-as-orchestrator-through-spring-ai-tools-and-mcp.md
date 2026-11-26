# ADR-003 Language model as orchestrator through Spring AI tools and MCP

Status: Accepted

## Context
Portfolio managers express intents in natural language ("sell 5 M of TotalEnergies to buy ASML, what happens to my tracking error?"). A language model is good at understanding intent and explaining results, but must not compute financial figures or decide compliance. The same capabilities should be usable from the copilot UI and from any MCP-compatible assistant.

## Decision
- The language model (Anthropic Claude through Spring AI `ChatClient`) only selects tools and explains their results. Eight tools are exposed with `@Tool`: `get_portfolio_overview`, `look_through_exposure`, `simulate_portfolio_impact`, `check_pretrade_compliance`, `prepare_order_draft`, `find_max_compliant_size`, `get_mandate_cockpit`, `compare_scenarios`. Each delegates to an application use case.
- The same tool object is registered as a `ToolCallbackProvider`, which the Spring AI MCP server starter exposes over HTTP/SSE.
- Each chat request gets its own tool instance with a widget collector: every tool result is captured and returned to the UI as a typed widget, so figures shown to the user come from the backend, never from generated text.
- Conversation memory is a bounded in-memory window per conversation id.
- The UI also offers direct quick actions calling the HTTP API, so the demo works without a model key.

## Consequences
- Numbers and approvals are deterministic and testable; the model can be swapped.
- Tool descriptions become part of the contract and must be kept precise.
- The model can still choose wrong arguments; inputs are validated and instrument names are resolved server side, and errors are returned to the model as explicit messages.

## Alternatives considered
- Model writes code or computes figures itself: not auditable.
- Hard-coded intent parser: brittle and loses the conversational value of the demo.
