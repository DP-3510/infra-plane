# API — Interfaces

Contract reference for infra-plane's internal service surface: the REST
endpoint reference plus the repository and service contracts that implement
it. Java consumers normally integrate through the sibling
`infra-plane-integration-sdk` repository rather than calling these directly.

## Pages

| Page | Content | Status |
|------|---------|--------|
| `README.md` (this page) | Directory index | landed (docs-06) |
| [endpoints.md](endpoints.md) | All 39 REST endpoints across 6 controllers — method, path, headers, params, body, response, permission | landed (docs-09a) |
| [repositories.md](repositories.md) | The five `*_RepositoryInt` contracts — signatures, `ProcessingResult` payloads, per-entity quirks, Mongo collections, module registration | landed (docs-09b) |
| [services.md](services.md) | The five `@Service` contracts plus the unannotated `Base_Service` helper — credential parameters, `SecurityController` guard per method, owned-resource/list/token-usage variants | landed (docs-09b) |

Endpoint tables are enumerated by grepping the controllers; contract tables
are verified signature-by-signature against `repositories/interfaces/**` and
`services/**`. See
[DOCUMENTATION_STANDARDS.md](../../DOCUMENTATION_STANDARDS.md).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-21
