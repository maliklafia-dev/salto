# Second opinion methodology

The second opinion is decision support for this demonstration, not an investment recommendation or a replacement for pre-trade compliance. Java calculates the scores. The language model can explain the evidence but cannot change a score, a signal or the mandate verdict. The scoring transforms below are transparent demonstration heuristics; they have not been calibrated or validated as investment predictions.

## Inputs and coverage

An evaluation applies proposed orders to an immutable shadow portfolio. An empty order list evaluates the current portfolio. The quantitative layer uses the existing risk lens on the complete portfolio. The three market layers use selected positive direct equity holdings after the simulation, weighted by their market values. Fund and cash positions are not represented as direct-equity market coverage. The response exposes measured metrics and the providers, freshness and as-of dates of their inputs.

Market selection is bounded to the largest ten positive direct equities and affected equities still held after the orders. A full exit removes the security from the market-layer weights. Input is limited to twenty orders. Missing measurements must be distinguishable from a neutral measured value. An unavailable layer keeps its configured weight and receives an explicitly identified neutral score of 50; the other layers are not silently reweighted.

LIVE, STALE, DEMO and mixed-source results describe the input data, not whether an HTTP request succeeded. A source marked DEMO contains synthetic data. Partial market coverage cannot establish a view of the entire fund.

## Scores

All scoring transforms are bounded to 0–100. User-supplied nonfinite or invalid numbers are rejected rather than clamped. The default weights are quantitative risk 35%, news 25%, fundamentals 25% and technicals 15%. Weights must be nonnegative and total 100%. The overall score is the weighted sum, rounded to two decimal places. Default signals are FAVORABLE at 65 or above, UNFAVORABLE below 40, and CAUTION otherwise.

### Quantitative risk

The layer compares annualized volatility, historical VaR95, historical CVaR95, tracking error, absolute beta and maximum drawdown before and after the simulation. VaR, CVaR and drawdown are expressed as positive losses.

For each available metric, calculate `change = clamp((after - before) / max(abs(before), 0.000001), -1, 1)`. The layer score is `clamp(50 - 50 * mean(change), 0, 100)`. Unchanged risk has score 50; halving all the metrics gives 75; doubling all gives 0. This measures change from the starting position, not an absolute assertion that a portfolio is safe. Baseline therefore has a neutral change score.

### News

Normalized tones in the domain contract must be finite and in the range -10 to 10. Each issuer's score is `50 + 5 * mean(tone)`, combined using represented holding values. Mean tone 2 gives score 60. Missing tones do not imply positive or neutral news coverage. Headline and valid-tone counts expose the basis of the measure. The current live headline adapters do not supply a numeric tone; those headlines remain visible but cannot establish a sentiment score. The demonstration provider supplies synthetic tones. Any future provider tone must be normalized to the domain scale explicitly.

### Fundamentals

With positive P/E and a positive, comparable sector-median P/E, an issuer's score is `clamp(50 + 50 * (median - PE) / median, 0, 100)`. P/E 20 against a median of 25 gives 60. Comparable peers must exist; a missing median or nonpositive multiple is unavailable evidence. This transform measures relative valuation and does not establish that a cheaper stock is better.

### Technicals

An issuer's score averages its available valid components:

- Trend: `clamp(50 + 250 * (SMA50 / SMA200 - 1), 0, 100)`, requiring positive moving averages.
- Three-month momentum: `clamp(50 + 250 * momentum3m, 0, 100)`, with momentum expressed as a fraction.
- RSI balance: `clamp(100 - 2 * abs(RSI14 - 50), 0, 100)`, requiring RSI in 0–100.

SMA50 110 against SMA200 100 gives 75; momentum 0.1 gives 75; RSI 60 gives 80. Their mean is 76.6667 before display rounding. Issuer scores are combined using represented holding values. The raw indicators remain visible to make the transform reproducible.

## Synthesis

Fast and Deep have request deadlines of 15 and 45 seconds and input-token ceilings of 40,000 and 120,000. Their model-call ceilings are 6 and 12; these are maximum allowances, not a target consumption. One tool-free call is sufficient: Fast requests a concise summary, Deep a more detailed comparison. No chat history or order-execution tools are available to the synthesis call.

The adapter checks a conservative prompt-size estimate before sending the request, limits output, and reports observed usage when available. A token count of -1 means the provider did not report usage; it does not mean zero consumption. The existing fidelity verifier checks recognized numbers and provider names against actual evidence. Additional conservative checks reject contradictory compliance, signal or freshness categories and execution-authority claims. Flagged prose is suppressed and replaced with an explicitly labeled deterministic explanation. These checks are safeguards, not a semantic proof of every free-text statement: the structured calculated values, statuses and sources remain authoritative. Offline mode makes zero model calls. Model failure, timeout and budget exhaustion return explicit outcomes.

Local workers and queues are bounded. Cancellation is best-effort: a deadline ends local waiting but cannot guarantee that a remote provider stopped processing the request. The deterministic arithmetic target excludes data retrieval. Live-provider latency and real-model quality require separate measurement; automated tests use synthetic market data and a model double.

## Decision provenance

The server returns an opaque opinion identifier and a SHA-256 hash of its evaluation input and evidence. A divergence decision references that server-owned evaluation. The client cannot supply authoritative hashes, model identities or source metadata.

A divergence is APPROVED compliance with CAUTION/UNFAVORABLE opinion, or REJECTED compliance with FAVORABLE opinion. It never changes compliance or authorizes execution. A decision requires the same portfolio, an available divergent opinion, an explicit proceed/abandon choice and a bounded justification. Unknown, expired, consumed or mismatched references are rejected. In-memory evaluation references are bounded and expire; a server restart invalidates them, while existing audit entries retain their normal persistence.

The audit chain records the decision, server evaluation hash, model/prompt identity and source identifiers. Source encoding `groups-v2` groups by provider, freshness and epoch second, then by nanosecond, retaining sorted distinct instrument identifiers. Length-prefixed values preserve delimiters unambiguously; epoch seconds plus nanoseconds reconstruct each full timestamp without truncation, including across second boundaries.

Records that fit retain the existing `groups-v2(provider,freshness,epochSecond,nanos+instrumentIds)` encoding. If the complete detail would exceed 2000 characters, `deflate-base64(groups-v2)` stores the same source string as UTF-8 bytes compressed with zlib-wrapped DEFLATE, then standard Base64. To recover it, decode Base64, inflate the zlib stream, decode UTF-8 and parse the unchanged length-prefixed groups-v2 fields. Length prefixes count Java UTF-16 string units. This changes only the source representation; the decision, evaluation hash, model, prompt and manager fields retain their existing format. No schema migration or rewrite of old entries is required.

The complete record is checked again after compression. Evidence that still exceeds capacity is rejected without truncation or audit append, and its opinion reference remains available until its normal expiry. An export reader must recognize `sourceEncoding`; inflation should be bounded when processing untrusted external files. This application encodes server-owned snapshots and adds no decompression endpoint.

This local POC has no authentication: the supplied manager identifier is a declaration, not verified identity. Hash chaining makes recorded changes detectable; it does not authenticate the person or establish investment suitability.
