# ADR-007 Quantitative risk methodology of the risk lens

Status: Accepted

## Context
Managers need market risk figures before and after a reallocation, and the second opinion needs a deterministic quantitative layer. Figures must be exact, reproducible, explainable and computed from the sourced daily prices of the market data service, including when only demo data is available.

## Decision
- Returns are simple daily returns of closing prices, aligned on the dates common to every series used. At least 60 common observations are required, one year (260) is requested.
- Portfolio returns weight the returns of the direct holdings by their market value over the total value; cash returns zero. Benchmark returns weight the returns of its constituents by benchmark weight.
- Volatility: sample standard deviation times the square root of 252. Historical VaR at level c: minus the empirical quantile at 1 - c with linear interpolation. CVaR: minus the mean of returns at or below that quantile. Parametric VaR: z(c) times the daily standard deviation, zero mean; 10-day figures scale by the square root of 10 (parametric only). Beta: sample covariance with the benchmark over the benchmark variance. Correlation: Pearson. Maximum drawdown: largest fall from a running peak of the cumulative value path starting at 1.
- Stress scenarios are sector shocks applied to look-through sector weights: rates up 100 bp, oil up 30 percent, equities down 20 percent and a European energy supply shock. Shocks are listed in the documentation as proof of concept assumptions.
- The risk lens is a capability of a quantitative risk agent, exposed over HTTP, as a direct command and over MCP.

## Consequences
- Every figure can be recomputed by hand or with any statistics package from the same prices.
- Simple and well known methods, stated limits: no fat-tail model, no factor decomposition, holdings without enough history reduce the common window.
- Demo prices give demo risk figures, labelled as such through the provenance of the series.

## Alternatives considered
- Monte Carlo VaR: heavier, less reproducible, not needed for a proof of concept.
- Log returns: equivalent at daily horizon; simple returns aggregate linearly across holdings.
- Look-through returns for funds held: the funds' own price series is used instead, simpler and coherent with their market value.
