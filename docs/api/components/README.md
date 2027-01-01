# API — Components

Contract pages for infra-plane's cross-cutting machinery: the authorization
facade, credential hashing, cached entity access, Mongo collection
resolution, the universal repository, and the performance module that tunes
them.

## Pages

| Page | Content | Status |
|------|---------|--------|
| `README.md` (this page) | Directory index | landed (docs-06) |
| [security-controller.md](security-controller.md) | `SecurityController` method inventory, `ValidateAction` helpers, guard call graph | landed (docs-09b) |
| [auth-hash-support.md](auth-hash-support.md) | `AuthHashSupport.hashAuthClearKey`/`compareAuthHashes`/`hashHeaderValue` — SHA-256 contract, constant-time compare, and call sites | landed (docs-09b) |
| [quick-entities-access.md](quick-entities-access.md) | `QuickEntitiesAccess` read-through facade over the `Saved*` stores | landed (docs-09b) |
| [mongo-collection-factory.md](mongo-collection-factory.md) | `MongoCollectionFactory` existence-checked collection resolution + `MongoClient` bean | landed (docs-09b) |
| [universal-repository.md](universal-repository.md) | Arbitrary-namespace ops, `_id` rules, `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` chunking, time-range scan + lazy index ensure, GridFS binary artifacts | landed (docs-09b) |
| [performance-module.md](performance-module.md) | `InfraPlanePerformanceModule` knobs, env builder, BuilderRegistry + typed-registry wiring | landed (docs-09b) |

See [DOCUMENTATION_STANDARDS.md](../../DOCUMENTATION_STANDARDS.md) for page
rules and the [subsystem page template](../../templates/subsystem-page.md).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
