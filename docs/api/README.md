# API Documentation

Public-surface reference for infra-plane. For this service the "API" is the
REST API served under `/infra-plane` plus the repository and service contracts
that implement it; Java consumers normally integrate through the sibling
`infra-plane-integration-sdk` repository instead of calling these directly.

## Subdirectories

| Directory | Content | Status |
|-----------|---------|--------|
| [interfaces/](interfaces/) | REST endpoint reference + repository/service contract pages | landed — docs-09a/b ([endpoints.md](interfaces/endpoints.md), [repositories.md](interfaces/repositories.md), [services.md](interfaces/services.md)) |
| [components/](components/) | Cross-cutting machinery contracts — security facade, auth hashing, cached entity access, Mongo resolution, universal repository, performance module | landed — docs-09b |

See [DOCUMENTATION_STANDARDS.md](../DOCUMENTATION_STANDARDS.md) for page rules.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
