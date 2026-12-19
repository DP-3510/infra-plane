# Service Documentation

Subsystem pages for the **infra-plane L2 service layer**
(`io.github.dp3510.infra_plane`) — the persisted-entity model that backs the
REST API: MongoDB document schemas, granular access control, secret handling,
and the saved-entities caches.

## Pages

| Page | Content | Status |
|------|---------|--------|
| `README.md` (this page) | Directory index | landed (docs-08a) |
| `data-models.md` | All MongoDB document schemas: Service, Config, ServiceReport, Token and their embedded permission/ownership structures; namespace resolution from env vars | landed (docs-08a) |
| `security-model.md` | Granular access: `SecurityController` authorization chain, `ValidateAction` permission checks, permission matrix per service method, ownership approvals, token→allowed-services→allowed-endpoints, known quirks | landed (docs-08b) |
| `secrets-management.md` | Secret flow end-to-end: `char[]` secret store, env vs Vault (`ADDITIONAL_VAULT_*`) sources, MongoDB auth secrets, post-boot wipe, never-logged guarantees | landed (docs-08b) |
| `module-security.md` | `LxModuleSecInt` boundary on `InfraPlanePerformanceModule` vs HTTP authorization; feat-03 adoption decisions | landed (docs-08b) |
| `saved-entities.md` | `Saved*` bounded caches, `INFRA_PLANE_SAVED_ENTITIES_*` knobs, `$ ls-*`/`$ rl-*`/`$ pg-*` commands (reload guarded by spring-running + mongo-available precondition), execution-engine reload/purge path (`SavedEntityStoreInt`, store adapters, `SavedEntitiesExecutor`) | landed (docs-08c) |

All pages follow [../DOCUMENTATION_STANDARDS.md](../DOCUMENTATION_STANDARDS.md)
and [../templates/subsystem-page.md](../templates/subsystem-page.md).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-19
