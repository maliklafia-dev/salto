# SALTO Angular frontend and project boundaries

Status: Accepted

## Context
The application is being renamed SALTO with supplied logo artwork. Its portfolio operations, source provenance, deterministic calculations, explicit opinion decisions and assistant behavior are already established. The requested Angular frontend replaces the native ES-module/no-build choice in ADR-010; its lifecycle, accessibility, source-truth and model-usage constraints remain binding. The repository also mixes maintained sources with generated output and local development evidence.

## Decision
- Keep one repository with `backend/` for the existing Java application, `frontend/` for Angular, `tools/` for portable build/test orchestration and `docs/` for maintained documentation. Keep the root small: README, changelog, ignore rules and an orchestration-only package manifest. Preserve Java package names and HTTP contracts; a brand change does not require an API or audit migration.
- Use Angular standalone components, typed API access and feature-oriented folders. The application shell owns navigation, theme, selected portfolio and the assistant workspace. Features own their route components and local state. Shared components are presentation-only; core services own cross-feature transport, preferences and bounded session alerts. No feature imports another feature's private implementation.
- Implement the actual views and assistant in Angular templates and components. Do not embed the old page in an iframe, copy native DOM renderers into a generic component, or retain a second active application. Reuse domain-neutral formatting, fixtures, visual tokens and accessible labels where appropriate.
- Keep a source feature's component TypeScript, template, style and unit test together. Place reusable API response/request types beside the transport layer, and browser journey tests in `frontend/e2e/`. Route-load secondary feature components lazily; keep the landing view eager when simplest.
- Pin Angular core 22.2.4, build/CLI 22.2.5 and TypeScript 6.0.3, with compatible RxJS and test dependencies locked after registry verification. The build/CLI patch removes the vulnerable Vite dependency reported by the initial installation audit. Node 24.19.0 satisfies the verified Angular engine requirement of ^24.15.0. Lock the dependency graph. No globally installed Angular CLI is required.
- Build Angular for production with AOT and external stylesheet output. Keep `optimization.styles.inlineCritical` false and subresource-integrity import-map insertion disabled. Compile feature styles into the application's external stylesheet bundle; do not use runtime component styles that would require inline-style permission. Keep the existing restrictive same-origin CSP, without unsafe-eval or unsafe-inline. If component runtime styling later becomes necessary, a separately reviewed per-response nonce design is required.
- Serve production Angular assets from the same Spring Boot origin as `/api` and the quote stream. Preserve existing hash URLs during migration, avoiding a new server catch-all that could shadow API errors. Development uses a same-origin Angular development proxy for `/api`; it does not require production CORS expansion.
- The maintained root build command builds the frontend before packaging the backend. Angular output remains under `frontend/dist/`; the backend resource configuration includes that output under packaged `static/`. The orchestration verifies the expected index/bundles exist and fails if a frontend build fails. A documented clean build cannot silently package stale frontend output. Direct backend-only test commands are distinct from the full application packaging command.
- Dependencies, build outputs, test reports, local tools, evidence and IDE metadata are ignored by Git and excluded in supported editor views. Maintain a shareable editor workspace definition plus local IntelliJ exclusions where available. Ignore rules alone do not remove tracked files; hygiene verification checks the Git index and the actual root layout.
- Preserve persisted audit data and original logo artwork. Before relocating sources or retiring the native frontend, create a recoverable snapshot of the current dirty/untracked work outside the active source tree, in ignored local evidence. Existing workflow paths remain in place and are hidden from normal editor browsing, not moved in a way that breaks their commands. Root runtime data remains explicitly configured to its existing absolute location for local launches.

## Consequences
Angular adds a frontend build and dependency installation prerequisite. The production server still serves one application and one API origin. Feature ownership and typed transport make behavior easier to locate and test, while the server retains all financial calculations and mandate authority.

The global external style bundle is a deliberate compatibility choice for the existing CSP. Feature styles remain organized beside their components but are composed into the bundle at build time. This avoids loosening security merely to accommodate framework defaults.

Moving Java sources changes filesystem paths, not packages or API identifiers. Build scripts, static-asset checks and browser server startup must be updated together. Existing files that are useful to developers remain tracked and visible in their appropriate directories; generated or local-only content is excluded instead.

## Alternatives considered
- Keep native modules and only rename the shell: simpler but does not meet the requested Angular architecture.
- Wrap the existing imperative application inside Angular: superficially quick but retains two ownership models and does not achieve the requested migration.
- Rewrite Java packages or split into separate repositories: unnecessary operational change for a frontend and project-organization request.
- Allow unrestricted inline styles/scripts: rejected; use externally compiled assets and the existing origin policy.
- Delete all ignored files to clean the tree: rejected because ignored folders can contain user audit data and valuable recovery evidence.
