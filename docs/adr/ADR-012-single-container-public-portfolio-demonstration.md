# Single-container public portfolio demonstration

Status: Accepted

## Context
SALTO needs a public browser demo on a free plan for visitors to its source repository and portfolio. The Angular console relies on the Spring Boot API and bundled fictional market data. The ordinary local profile can also use provider credentials and persist audit records.

## Decision
Deploy one Docker web service on Render using the same Spring Boot JAR for the Angular console and its API. Build locked Angular dependencies and Java 21 in separate image stages. Run the JAR under an unprivileged account and use the platform port. Use the deterministic copilot status endpoint as the readiness check.

Configure the public instance with fictitious market data, model credentials absent, MCP disabled and an ephemeral audit store. Display the shared nature of the demo journal and direct visitors to use fictional input. Keep model-provider configuration separate. Run the Java suite, Angular architecture checks, Chromium journeys and a container smoke check in CI before publishing a verified release.

## Consequences
The UI and API share an HTTPS origin, and visitors can try the controls without an API key. Cold starts, process resets and shared ephemeral demo state are expected on the free tier. The audit is illustrative, and the service has no personal accounts or production trade integrations. Real OpenAI configuration and integration verification remain separate from the anonymous demo.

## Alternatives considered
Static-only hosting cannot exercise the Java API. Separating the UI and API adds cross-origin deployment configuration. A private or paid hosted environment could support authenticated provider access and retention if a future requirement justifies it.
