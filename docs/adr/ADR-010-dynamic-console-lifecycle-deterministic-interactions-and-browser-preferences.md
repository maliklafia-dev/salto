# Dynamic console lifecycle, deterministic interactions and browser preferences

Status: Accepted

Frontend implementation update: ADR-011 supersedes the native ES-module/no-build choice at the user's request for Angular and SALTO branding. The lifecycle, source provenance, explicit model usage, preference and governance decisions below remain applicable.

## Context
The console already uses static ES modules, local fonts, a strict same-origin content security policy and immutable server-side simulations. Market quote streams, direct capability commands, sourced risk reports and server-bound second opinions are available, but the browser does not expose them together. Repeated interaction must not spend model tokens, display a response for an obsolete scenario, or confuse hypothetical limits with the actual mandate.

## Decision
- Extend the existing console and design tokens without a frontend framework, runtime dependency, external asset or bundling step. Keep French labels, IBM Plex Sans, visible focus states and responsive views.
- Give mounted views an explicit disposal function. Dispose their requests, subscriptions and timers on navigation or fund changes. Capture the fund and input revision for every asynchronous operation; only the current revision may publish a result. An aborted request is not a user-facing failure.
- Consume the existing same-origin `quotes` event from `/api/market/stream`. Keep at most one stream and one fallback refresh timer for the active market panel. Show provider, source timestamp and freshness from the server. Connection status is separate from data freshness: reconnection never promotes DEMO or STALE data to LIVE. The browser's configurable fallback polling interval does not change the server's quote refresh cadence.
- Maintain at most 100 session alerts, deduplicated by event identity. Alerts describe observed connection/freshness transitions and actual simulation results; they are not an investment signal or an invented news stream. Do not persist quote boards, conversations, opinions, manager identities or decisions in browser settings.
- Debounce continuous simulation inputs by 300 milliseconds. Order size and hypothetical mandate parameters call the existing simulation, compliance and risk endpoints. A separate additive stress endpoint applies the existing named `StressScenario` assumptions at a bounded intensity between zero and two to the actual before/after look-through exposures. It performs no price-history fetch and does not change the domain methodology or real mandate.
- Quick actions and their keyboard shortcuts send explicit capability commands to the existing chat endpoint even when a language model is configured. They never submit their human-readable labels as free-text prompts. A multi-result quick action may make a bounded sequence of explicit commands. Actions with side effects, including draft creation, still require an explicit user activation.
- Request a second opinion only through a labelled explicit action. Changing sliders, preferences, quotes or funds never invokes synthesis. Mark the displayed opinion obsolete when its scenario changes, and prevent recording a decision against that obsolete reference. The decision endpoint receives only the server opinion reference, declared manager, explicit proceed/abandon choice and justification.
- Store a versioned, allowlisted preference object in local storage: assistant layout, supported risk display options, stress controls, opinion weights/mode, source display and fallback refresh interval. Validate types, finite ranges, enums and the weight sum on load and save. Unknown fields and corrupt or unavailable storage fall back safely. Never persist or restore mandate overrides as real policy.
- Provide keyboard equivalents for resizing, hiding, restoring and collapsing the assistant. Ctrl/Cmd+K opens a labelled command dialog; keys 1–9 select defined quick actions outside editable controls. Dialog focus is contained and restored, Escape closes the topmost dialog, and shortcuts do not interfere with typing or browser modifier shortcuts.
- Add test-only browser tooling with a locked dependency graph. Java and real-browser tests are both required checks; served production assets remain dependency-free. Automated accessibility checks are supplemented by keyboard, responsive layout and real executable smoke checks.

## Consequences
- Existing server contracts and compliance authority remain intact. The stress endpoint is additive and computes through existing application/domain collaborators.
- Lifecycle and revision guards add small browser-side coordination, but make races, navigation and reconnection testable without global mutable request state.
- Preferences belong to one browser and are untrusted input. Local storage failure affects remembering a choice, not the ability to use the console.
- Alert history is session-local and bounded; it is not the tamper-evident audit trail. The existing POC does not authenticate managers.
- Browser tests require Node and a compatible browser for development; application users need neither a build tool nor a new service.

## Alternatives considered
- A framework rewrite with a client-side state library: unnecessary migration risk and a new build pipeline for a console whose existing modules already provide the needed boundaries.
- One global timer that rerenders every view: loses edits and focus, creates stale-result races and refreshes expensive endpoints when they are not visible.
- Computing risk, stress or opinion scores in JavaScript: duplicates financial rules and violates the server's calculation authority. The browser only formats server results and selects already-computed confidence/horizon values.
- Persisting full working sessions or selecting API credentials/providers in the browser: increases disclosure risk and conflicts with server-side provider policy. Only bounded presentation preferences are retained.
