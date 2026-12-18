# Infra-plane Documentation

Documentation for the **`io.github.dp-3510:infra-plane`** service — the L2
deployable Spring Boot application backed by MongoDB that runs on the DP-3510
core runtime. This index defines the purpose-based tree adopted under the
core-2.0-release docs parity work (section 04, docs-06, 2026-12-18): evergreen,
version-agnostic pages live in the directories below; the version-scoped tree
for the current release line lives under `docs/2.0.0/`.

The page-by-page record of the `docs/1.5.1` → `docs/2.0.0` migration and of this
evergreen adoption is [MIGRATION_MAP.md](MIGRATION_MAP.md).

## Information architecture

| Directory | Audience | Content | Status |
|-----------|----------|---------|--------|
| [architecture/](architecture/) | Contributors, integrators | System design: L2-over-core boot sequence, package/module map, request flow (HTTP → controller → service → authz → repository → MongoDB), saved-entities caches | landed — [architecture/README.md](architecture/README.md) index + 4 pages (docs-07) |
| [api/](api/) | Consumers (HTTP/SDK), contributors | REST endpoint reference and repository/service contract pages | landed — [api/README.md](api/README.md) + [interfaces/endpoints.md](api/interfaces/endpoints.md) + [interfaces/repositories.md](api/interfaces/repositories.md) + [interfaces/services.md](api/interfaces/services.md) + [components/](api/components/) contract pages (docs-09a/b) |
| [service/](service/) | Contributors, integrators, operators | L2 service layer: MongoDB document schemas, granular access control, secrets, saved-entities caches | landed — [service/README.md](service/README.md) index + [data-models.md](service/data-models.md) (docs-08a) + [security-model.md](service/security-model.md)/[secrets-management.md](service/secrets-management.md)/[module-security.md](service/module-security.md) (docs-08b) + [saved-entities.md](service/saved-entities.md) (docs-08c) |
| [guides/](guides/) | Consumers, operators | Task-oriented guides: getting started, configuration, integration (SDK consumer, docker), examples, migration | partially populated — [guides/README.md](guides/README.md) + [getting-started.md](guides/getting-started.md) + [configuration.md](guides/configuration.md) + [integration/](guides/integration/) landed (docs-10a); [examples/](guides/examples/) still planned |
| [operations/](operations/) | Operators | Runtime operations: terminal/`$`-commands, diagnostics, known issues, platform support | partially populated — [operations/README.md](operations/README.md) + [terminal.md](operations/terminal.md) + [known-issues.md](operations/known-issues.md) + [platform-support.md](operations/platform-support.md) landed (docs-10a); [examples/](operations/examples/) still planned |
| [testing/](testing/) | Contributors | How infra-plane is tested: suite layout, running tests, test conventions, guarantees registry | landed — [testing/README.md](testing/README.md) + [guarantees-registry.md](testing/guarantees-registry.md) (docs-10b) |
| [reference/](reference/) | All | Configuration reference (every env var with real defaults) and coding conventions | landed — [reference/README.md](reference/README.md) + [configuration/](reference/configuration/) consolidated env-var reference + [conventions/](reference/conventions/) pages (docs-11) |
| [development/](development/) | Contributors | Onboarding: clone → build → test → first contribution; repo internals, versioning, maintenance | landed — [development/README.md](development/README.md) + [onboarding.md](development/onboarding.md) + [versioning.md](development/versioning.md) + [maintenance.md](development/maintenance.md) (docs-10b) |
| [templates/](templates/) | Doc authors | Page templates every subsystem page follows | populated — [templates/subsystem-page.md](templates/subsystem-page.md) (docs-06) |
| [2.0.0/](2.0.0/) | All | Version-scoped tree for the 2.0.0 release line: getting started, migration guide, per-variable arguments, known issues, platform support, usage, components | live — [2.0.0/README.md](2.0.0/README.md); exempt from `Last verified` footers |

## Reading order

1. **New to infra-plane:** [guides/getting-started.md](guides/getting-started.md)
   → [reference/configuration/](reference/configuration/) for the env-var
   contracts (per-variable pages for the 2.0.0 line live under
   [2.0.0/arguments/](2.0.0/arguments/)).
2. **Integrating with infra-plane:** REST API reference under
   [api/](api/) ([api/interfaces/endpoints.md](api/interfaces/endpoints.md))
   and the integration SDK docs in the sibling
   `infra-plane-integration-sdk` repository — see
   [guides/integration/sdk-consumer.md](guides/integration/sdk-consumer.md).
3. **Operating a running infra-plane:** [operations/terminal.md](operations/terminal.md)
   → [operations/known-issues.md](operations/known-issues.md)
   → [operations/platform-support.md](operations/platform-support.md); the
   version-scoped 2.0.0 records remain under [2.0.0/](2.0.0/).
4. **Upgrading from 1.5.x:** [2.0.0/migration.md](2.0.0/migration.md) →
   [MIGRATION_MAP.md](MIGRATION_MAP.md) for the docs-side record.
5. **Configuring:** [reference/configuration/](reference/configuration/) —
   the consolidated env-var reference (docs-11); per-variable pages for the
   2.0.0 line live under [2.0.0/arguments/](2.0.0/arguments/README.md).
6. **Contributing to infra-plane:** [development/](development/) →
   [../CONTRIBUTING.md](../CONTRIBUTING.md) →
   [../STYLE_GUIDE.md](../STYLE_GUIDE.md).

## Rules for this tree

- Every page follows [DOCUMENTATION_STANDARDS.md](DOCUMENTATION_STANDARDS.md)
  and, for subsystem pages, [templates/subsystem-page.md](templates/subsystem-page.md).
- Every factual claim is verified against source — no invented behavior,
  defaults, or commands. Config defaults cite the parsing site
  (`builders/env/**`, `loaders/env/**`, or the core `modules/*Module.java` /
  `builders/env/*` class).
- Evergreen pages carry a **Last verified** marker (`2.0.0-beta-01 — <date>`);
  `docs/2.0.0/` version-scoped pages are exempt.
- Diagrams are Mermaid and must be verified against real wiring before landing.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
