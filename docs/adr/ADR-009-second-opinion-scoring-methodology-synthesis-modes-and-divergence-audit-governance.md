# ADR-009 Second opinion scoring methodology synthesis modes and divergence audit governance

Status: Accepted

## Context
While the compliance engine deterministically checks mandate restrictions (exclusions, limits, ESG thresholds), portfolio managers also need an informed second opinion on whether a compliant trade is prudent given prevailing market conditions. Conversely, when a trade is rejected or flagged caution, managers need a clear multi-dimensional assessment. When a manager chooses to proceed despite an unfavorable opinion, institutional governance demands an immutable, tamper-evident record of the divergence and the manager's justification.

## Decision
- **Deterministic 4-layer scoring model in domain**:
  - The domain computes an objective score from 0 to 100 as the weighted sum of four independent analytical layers:
    - Quantitative risk (default 35%): changes in volatility, VaR, CVaR, tracking error, beta, and maximum drawdown before and after the simulated reallocation.
    - News & macro context (default 25%): news sentiment, headline coverage, and tone across affected issuers.
    - Fundamental valuation (default 25%): valuation multiples relative to sector medians for issuers involved in the trade.
    - Technical indicators (default 15%): trend alignment (SMA50 vs SMA200), Wilder RSI14, and intermediate momentum.
  - Deterministic signal thresholds: FAVORABLE (score >= 65), UNFAVORABLE (score < 40), and CAUTION (40 to 64 inclusive). Weights and thresholds are configurable.
- **Synthesis agent and budget modes**:
  - A synthesis sub-agent synthesizes tool outputs and layer scores into an executive narrative.
  - Two execution modes enforce strict budgets:
    - Fast mode: up to 6 model calls and 40,000 input tokens, target p95 <= 15s.
    - Deep mode: up to 12 model calls and 120,000 input tokens, target p95 <= 45s.
  - The synthesis rationale passes through the deterministic `FidelityVerifier` to ensure every cited metric and source matches tool results.
- **Divergence governance in audit trail**:
  - When the pre-trade compliance verdict and the opinion signal diverge (e.g. compliance APPROVED but opinion UNFAVORABLE), the manager's decision (proceed or abandon) with required rationale is journaled.
  - The audit entry links the SHA-256 hash of the opinion inputs, model id, prompt version, and source data in the embedded H2 tamper-evident hash chain.

## Consequences
- The scoring calculation remains purely deterministic and fast (< 200 ms backend time), completely independent of model availability.
- The language model explains and synthesizes but never assigns or modifies numerical scores.
- Fast mode guarantees quick turnaround during trading hours; Deep mode provides in-depth rationale for committee reviews.
- Retained decision records are linked to server-owned evaluation evidence in the existing tamper-evident audit trail. The existing retention policy and unauthenticated POC limits still apply.

## Implementation clarification

The formulas and independently calculated reference values are specified in [Second opinion methodology](../second-opinion.md). The scores are transparent demonstration heuristics, not calibrated investment predictions. Missing observations are explicitly reported and receive a neutral conventional score; represented direct-equity coverage is separate from full-portfolio quantitative risk.

An isolated synthesis port explains already calculated evidence with no tools or conversation history. One call per mode is sufficient; the original call budgets are ceilings. Bounded executors, prompt-size checks, output limits and a shared request deadline limit local work. Fidelity checks and trade-directive rejection suppress unsupported output in favor of a deterministic fallback. Offline mode reports no model use. The latency percentiles above remain performance targets and require live measurement.

Each evaluation receives an opaque server reference. Divergence recording resolves that reference, checks portfolio and divergence, and derives hashes, model/prompt and sources on the server. References are bounded, expire and are consumed after a successful append. No authentication is introduced: manager identifiers remain self-reported. This design preserves the existing audit schema and compliance authority.

Source provenance uses length-prefixed `groups-v2` tuples. A high diversity of nanosecond timestamps can exceed the existing 2000-character detail field even on the demonstration portfolio. The accepted refinement retains the uncompressed representation for fitting records and adds a versioned `deflate-base64(groups-v2)` fallback over the exact UTF-8 source string. Standard-JDK zlib compression preserves all distinct source tuples without a new dependency or schema migration. The full-record capacity check remains authoritative after compression; rejection neither appends a partial record nor consumes the opinion reference. The format and decoding order are documented in the methodology guide.

## Alternatives considered
- Model-assigned opinion scores: rejected because LLM scores are non-deterministic, irreproducible, and risk hallucination.
- Separate governance table: rejected to maintain a single unified, tamper-evident SHA-256 hash chain for all pre-trade actions.
