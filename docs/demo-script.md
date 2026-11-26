# Demo script

Start the application with an Anthropic key, open http://localhost:8080. Without a key, use the demonstrations drawer in the copilot panel: they call the same engines through the HTTP API. The fund switcher in the top bar selects the fund (the numbers below are for `AMUNDI-EUR-ISR`).

| # | Portfolio manager says (French) | Tools | Expected result |
| --- | --- | --- | --- |
| 1 | « Quelle est notre exposition réelle au secteur de l'énergie en tenant compte de nos fonds diversifiés ? » | look_through_exposure | 11.85% in total: 7.00% direct (TotalEnergies) and 4.85% through the Euro Stoxx 50 and Energy ETFs |
| 2 | « Si je vends 5 millions de TotalEnergies pour acheter de l'ASML, comment cela impacte-t-il ma tracking error ? Est-ce conforme à notre mandat ISR ? » | simulate_portfolio_impact, check_pretrade_compliance | Tracking error 2.47% → 2.17%; REJECTED: ASML reaches 12.62% of assets once the ETF is looked through (limit 10%) |
| 3 | « Et si on ramène le swap à 2 millions ? » | simulate_portfolio_impact, check_pretrade_compliance | APPROVED: ASML, the largest issuer after the trade, stays at 9.62% (limit 10%) |
| 4 | « C'est validé, prépare le brouillon d'ordres pour la table. » | prepare_order_draft | Draft for the dealing desk, market orders, nothing is sent. The journal records it |
| 5 | « Je veux acheter 3 millions de l'ETF Amundi MSCI Europe Materials. Ça respecte notre mandat ISR ? » | check_pretrade_compliance | REJECTED twice: thermal coal hidden in the ETF (Glencore 0.36%) and carbon intensity 66.8 above the benchmark 64.6 |
| 6 | « Avons-nous une exposition à la Russie ? » | look_through_exposure | 0% after look-through; buying Lukoil would be rejected by the sanctions rule |

Beyond the chat

| # | In the console | Expected result |
| --- | --- | --- |
| 7 | Simulator: sell 5 M€ TotalEnergies, buy 5 M€ ASML, then Analyze | REJECTED, and the largest compliant size is found automatically: 2,380,000 EUR (47.6 % of the request) |
| 8 | Mandate cockpit | Three gauges for the ISR fund: largest issuer 8.81 % of 10 %, carbon 51.2 against 64.6, widest sector gap 7.15 points of 8; open the CORE fund and see gauges to watch (largest issuer 9.5 % of 10 %) |
| 9 | Mandate: raise the issuer limit to 15 %, apply, go back to the simulator | The 5 M€ swap is now APPROVED, flagged as sandbox; the banner reminds that the real mandate is unchanged, and the order draft still uses the real mandate |
| 10 | Comparator: the three prepared options | Swap 5 M€ to ASML REJECTED (tracking error 2.17 %, carbon 39.5), swap 2 M€ to Siemens APPROVED (2.28 %, 46.7), ETF Materials REJECTED (carbon 66.8) |
| 11 | Switch to the world climate fund | Different benchmark (MSCI World demo subset) and mandate (carbon at most 70 % of the benchmark); the demonstrations adapt |
| 12 | Audit journal | Each step above is listed with its verdict, sandbox runs are flagged, the chain status is valid; export to CSV |

Talking points
- The model never computes: every number on screen comes from a tool result rendered as a widget.
- The same tools are available to any MCP client at `/sse`.
- The real portfolio is never modified: each simulation works on an immutable shadow copy.
- A rule is a composable specification: adding a mandate constraint is a new class, not a change to the engine.
- The journal is tamper evident (hash chain) but not tamper proof, and the demo has no user identity: both are stated limits, not hidden ones.
