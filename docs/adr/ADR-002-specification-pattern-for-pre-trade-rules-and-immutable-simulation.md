# ADR-002 Specification pattern for pre-trade rules and immutable simulation

Status: Accepted

## Context
Pre-trade controls combine heterogeneous rules: exclusions (activities such as thermal coal, controversial weapons, tobacco; countries such as Russia), concentration limits (10% per issuer) and ESG thresholds relative to the benchmark (carbon intensity). Mandates differ by fund and rules are added often. Every decision must be explained. Simulations must never alter the real portfolio, and several simulations of the same portfolio may run concurrently.

## Decision
- A generic `Specification<T>` interface with `isSatisfiedBy`, `and`, `or` and `not` is the building block. Instrument-level specifications (`involvedIn(activity)`, `domiciledIn(country)`) are composed into exclusion criteria.
- A `ComplianceRule` is a `Specification<ComplianceContext>` that also produces a human-readable justification. A `Mandate` is a named list of rules. The `ComplianceEngine` evaluates every rule of the mandate on the look-through view of the simulated portfolio and returns a `ComplianceReport` (APPROVED only when all rules pass).
- `Portfolio` is an immutable record. Applying proposed orders returns a new "shadow" portfolio (sells first, then buys funded by cash) and fails fast on overselling or insufficient cash.
- Amounts are `Money` (BigDecimal, scale 2, HALF_EVEN) and weights are `Weight` (BigDecimal fraction, scale 10).

## Consequences
- New rules are new classes or new compositions; the engine does not change.
- The same look-through view feeds exposure, drift and compliance, so the three answers are consistent.
- Immutability makes simulations thread-safe and side-effect free, at the cost of copying small collections.

## Alternatives considered
- A rule engine product (Drools): heavy for a POC and less readable in code review.
- Mutable portfolio with undo: error-prone and unsafe with concurrent simulations.
