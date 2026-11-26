# ADR-008 Agent routing and fidelity verification of agent replies

Status: Accepted

## Context
With five agents (compliance, quantitative risk, news and geopolitics, fundamentals, technicals), each question must reach the right one cheaply. Models can still write a figure or a source that no tool returned; in finance an unverified number must never look like a fact, but automatic retries cost tokens on every request.

## Decision
- Routing is deterministic first: weighted keyword rules per agent (French and English). A clear winner is used with no model call. On no match or a tie, a routing port asks a small model to choose one agent id among the declared ones; any other answer, or an unavailable model, routes to the compliance agent. The routing call counts in the trace and in the budget.
- New agents own sourced read-only tools: news of a holding or of the five largest holdings, fundamentals with the median of sector peers, technical indicators (50 and 200 day averages, 14 day Wilder RSI, 3 and 12 month momentum) computed in the domain from daily closes.
- A deterministic fidelity verifier in the application checks each agent reply against the data of its tool results: every number written (ignoring dates, years and small counts) must match a tool value within the rounding written, directly, as a percent of a fraction or in millions of an amount; every provider named must appear in the results. Unverified passages are returned as flags with the reply; they are not retried automatically.
- A manager can ask to re-verify a reply once: the same agent reruns with the flagged passages to correct, and its new reply is verified again. Replies eligible for re-verification are kept in a bounded memory.

## Consequences
- Most questions route without any model call; ambiguous ones cost one small call.
- Figures shown are either verified or visibly flagged; tokens are spent on correction only when the manager asks.
- The verifier is conservative: a correct figure derived by arithmetic the tools did not return is flagged, which pushes agents to quote tool values.

## Alternatives considered
- Model-only routing: one more paid, non-deterministic call per question.
- Automatic retry on every flag: more tokens and latency on every request.
- Structured output with citations only: harder to read, and models still paraphrase numbers.
