# Architecture

System-design pages for the infra-plane service (`io.github.dp-3510:infra-plane`,
package `io.github.dp3510.infra_plane`): how the L2 application boots over the
core L0 runtime, how its packages and Spring beans are wired, how a REST request
flows from HTTP through authorization to MongoDB, and how the bounded
saved-entities caches work.

infra-plane is the **L2 service layer**: `Main.main` bootstraps core through
`CoreBootstrapModule`, then `L2AppStarterImpl` runs the infra-plane data loaders
and terminal command setters, and finally a Spring Boot context launched
through the `SpringRuntimeModule` holder serves the `/infra-plane` REST
surface backed by MongoDB — with `$ spring-stop`/`$ spring-start`/`$ spring-restart`
terminal commands for runtime control of that web layer, `$ mongo-status` for
live MongoDB diagnostics (including the honest degraded states when mongo is
disabled or unreachable), and lazy per-call collection resolution that
self-heals when collections appear after boot.

## Pages

| Page | Content | Status |
|------|---------|--------|
| [module-orientation.md](module-orientation.md) | Package/module map of `io.github.dp3510.infra_plane.*`, Spring wiring, `ModuleManager` usage, package dependency graph | landed — docs-07 |
| [boot-sequence.md](boot-sequence.md) | L2-over-core startup: `Main.main` → `CoreBootstrapModule` → `L2AppStarterImpl` → loaders → command setters → `SpringRuntimeModule.launchInitial` → `app.run()`; plus the `$ spring-stop`/`$ spring-start`/`$ spring-restart` runtime lifecycle and degraded mongo mode | landed — docs-07 |
| [request-flow.md](request-flow.md) | HTTP request path: controller → auth-hash → service → `SecurityController` authorization → repository → MongoDB; `ProcessingResult` propagation | landed — docs-07 |
| [saved-entities.md](saved-entities.md) | `Saved*` bounded in-RAM entity stores, `QuickEntitiesAccess` read-through cache, `$ ls-*`/`$ rl-*`/`$ pg-*` command triggers | landed — docs-07 |

## Rules

- Every diagram is an embedded ```mermaid block verified against the real
  wiring — see [DOCUMENTATION_STANDARDS.md](../DOCUMENTATION_STANDARDS.md).
- Claims cite real classes under `io.github.dp3510.infra_plane.*` and the core
  packages they extend (`io.github.dp3510.core.*`).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-19
