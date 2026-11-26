# ADR-005 Orchestrated interaction layer with a capability registry and domain sub-agents

Status: Accepted

## Context
A single copilot sees every tool on every request. This costs input tokens, increases wrong tool choices as tools are added (market data, risk, news, fundamentals, technicals), and offers no place to enforce budgets or to route requests that need no language model, such as quick questions whose capability and arguments are already known. Upcoming features add several specialised agents with their own tools, and the cost and latency of each request must be visible. ADR-003 remains in force: the model never computes figures or decides compliance, and every figure shown comes from a tool result.

## Decision
- A capability registry in the application layer is the single source of truth for what the copilot can do. A capability has a stable id (the current tool name), a description, a parameter schema, the agent that owns it, and a handler that calls an existing use case. The MCP server and the chat agents are both built from the registry.
- An orchestrator in the application layer is the only entry point for copilot requests. It routes in two steps: a request that names a capability and its arguments runs that capability directly with no model call; any other request goes to a sub-agent. A lightweight routing model is added only when more than one sub-agent exists.
- A sub-agent is an agent id, a system prompt and the subset of capabilities it owns. The first sub-agent is the compliance agent with the eight existing capabilities. Agents run behind an application port; the Spring AI implementation lives in infrastructure.
- Every request carries a budget (tool calls, model calls) and returns an execution trace: route, agent, capabilities called, model calls, token counts when reported, duration. Traces never contain keys or message text.

## Consequences
- Deterministic requests become faster and free; free-text requests see fewer tools as agents are added.
- Adding an agent means registering capabilities and a prompt, not editing a central tool class.
- The tool contract exposed over MCP is generated from the registry and must stay stable; a snapshot test protects it.
- One more layer to understand, and budgets must be tuned per agent.

## Alternatives considered
- Keep one agent with all tools: simplest, but token cost and tool confusion grow with every feature, and there is no place for budgets.
- Route everything through a model, including quick questions: adds a paid, non-deterministic call where the intent is already known.
- One process or MCP server per agent: stronger isolation, but network hops and deployment cost are not justified for a single-process console.
