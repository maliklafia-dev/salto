# ADR-004 Audit trail behind an outbound port with an embedded H2 store

Status: Accepted

## Context
Pre-trade decisions (simulations, compliance checks, capacity searches, scenario comparisons, order drafts) must be reviewable afterwards. The demo has no authentication, no external database and must start with a single command. The journal must survive a restart, be exportable, and show if a stored entry was altered. An audit failure must never prevent a pre-trade answer.

## Decision
- The domain defines `AuditEntry` and the outbound port `AuditLog` (record, recent with filters, verify integrity). The application layer records through an `AuditTrail` recorder that catches every failure and reports it to the operator log only.
- Two adapters implement the port: an in-memory one (default fallback, tests) and a JDBC one using plain `javax.sql.DataSource` with parameterised statements. The configuration creates an embedded H2 file database; if it cannot be opened the application falls back to the in-memory adapter and logs a warning.
- Each entry stores the SHA-256 hash of its content chained to the previous entry hash, so a modified or removed entry is detected by the integrity check.
- Only the 5,000 most recent entries are kept. The only new dependency is `com.h2database:h2`, managed by the Spring Boot BOM; no JDBC starter, no connection pool, no ORM.
- The HTTP API is read-only: list with filters and export as CSV or JSON. CSV cells starting with a formula character are neutralised.

## Consequences
- The core stays free of any database type; replacing H2 by a server database means writing one adapter.
- The hash chain gives tamper evidence, not tamper prevention: someone with file access can rewrite the whole chain. A production system needs an external signed store.
- There is no actor field because the demo has no authentication; this is a documented limitation.
- A single H2 file allows one application instance; a second instance falls back to memory.
- Recording runs synchronously and adds a small cost per request, bounded by the retention limit.

## Alternatives considered
- Spring Data JPA with a connection pool: heavier, pulls ORM concepts into a POC, and no need for mapping.
- Plain log file: no filtering, no integrity check, awkward export.
- Asynchronous recording through a queue: more moving parts and entries can be lost on shutdown.
