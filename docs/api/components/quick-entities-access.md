# QuickEntitiesAccess + Saved* stores — cached entity reads

`io.github.dp3510.infra_plane.tools.QuickEntitiesAccess` is the read-through
facade every authorization decision uses to load `Service_Model`,
`Config_Model`, `ServiceReport_Model`, and `Token_Model` documents. Behind it
sit four static bounded in-RAM stores — `SavedServices`, `SavedConfigs`,
`SavedServiceReports`, `SavedTokens` under `tools/saved_entities/` — that turn
repeated authorization lookups into cache hits. This page covers the **access
contract**; the store internals (eviction, TTL, size bounds, `$ ls-*`/`$ rl-*`/
`$ pg-*` commands) are documented in
[saved-entities.md](../../architecture/saved-entities.md).

**Source:** `tools/QuickEntitiesAccess.java`, `tools/saved_entities/Saved*.java`
**Audience:** contributors, SDK integrators

## Method inventory

Four symmetric `public static` fetchers, one per entity type:

| Method | Returns | Cache store consulted | Repository resolved via `ModuleManager.requireModule` |
|--------|---------|-----------------------|--------------------------------------------------------|
| `fetchService(String id)` | `Service_Model` or `null` | `SavedServices` | `Services_RepositoryInt` |
| `fetchConfig(String id)` | `Config_Model` or `null` | `SavedConfigs` | `Configs_RepositoryInt` |
| `fetchServiceReport(String id)` | `ServiceReport_Model` or `null` | `SavedServiceReports` | `ServiceReports_RepositoryInt` |
| `fetchToken(String id)` | `Token_Model` or `null` | `SavedTokens` | `Tokens_RepositoryInt` |

## Read path (identical for all four)

```mermaid
flowchart TD
    A["fetchX(id)"] --> B{"SavedX.contains(id)?<br/>(refreshes lastActivity + runs eviction)"}
    B -->|"hit"| C["SavedX.get(id) → model"]
    B -->|"miss"| D["ModuleManager.requireModule(X_RepositoryInt.class)"]
    D -->|"null (not registered)"| N["return null"]
    D -->|"repository"| E["repository.fetchById(id)"]
    E -->|"!success"| W["log WARNING 'X [id] does not exist.'<br/>return null"]
    E -->|"success"| F["SavedX.add(id, model) → return model"]
```

Contract details verified against source:

- **Cache hit:** `Saved*.contains(id)` refreshes `lastActivity` and triggers
  `tryToClear()` (TTL + size eviction, amortized to at most one sweep per
  `INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS` interval per store) before
  returning `true`; `get(id)` then returns the model.
- **Cache miss:** the typed repository is resolved through
  `ModuleManager.requireModule(X_RepositoryInt.class)` — the registration the
  repository constructors perform (see
  [repositories.md](../interfaces/repositories.md#wiring-and-module-registration)).
  A missing module returns `null` after logging a distinct `WARNING`
  identifying the absent repository module (previously the failure surfaced
  only through the registry's own log).
- **Repository failure:** any unsuccessful `fetchById` result logs
  `LogStatus.WARNING` (`"Service/Config/Report/Token [id] does not exist."`)
  and returns `null` — the entity is **not** negatively cached.
- **Success:** the model is added to the `Saved*` store via `Saved*.add`
  (which itself is a no-op if the id is already present) and returned.
- **`null` id:** `Saved*.contains(null)`/`get(null)` return `false`/`null`,
  so the call falls through to the repository, whose own `null`/empty
  validation produces the `ERROR` result — still surfaced as `null` here.

## Who calls it

`QuickEntitiesAccess` is the **only** entity-read path inside the
authorization chain — `SecurityController` guards and the owned-list service
methods all go through it, never through the repositories directly:

- `SecurityController.isServiceAuthorized` → `fetchService`
- `approveConfigOwnerShip` → `fetchService` + `fetchConfig`
- `approveServiceReportOwnerShip` → `fetchService` + `fetchServiceReport`
- `approveTokenOwnerShip` / `isAuthorizedTokenUsage` → `fetchService` +
  `fetchToken`
- `hasAccessForConfig` / `hasAccessForServiceReport` → the `fetchConfig` /
  `fetchServiceReport` calls above
- `Configs_Service.fetchOwnedList`, `ServiceReports_Service.fetchOwnedList`,
  `ServiceReports_Service.replaceContentOfOwnedById` → per-item fetches

Because every guard resolves entities through this facade, a cached (possibly
stale within the TTL window) model is what authorization actually evaluates —
there is no per-request Mongo round-trip on the hot path.

## Write-side interaction

The `Saved*` stores are kept coherent with MongoDB by the repositories:
`place`/`replaceById` call `Saved*.update` (no-op for uncached ids) and
`removeById` calls `Saved*.delete`. Terminal commands `$ ls-*`, `$ rl-*`,
`$ pg-*` (`L1CommandSetter`) operate on the stores directly — see
[saved-entities.md](../../architecture/saved-entities.md) for the full store
contract and command table.

## Related

- [saved-entities.md](../../architecture/saved-entities.md) — store internals:
  `HashMap` + `lastActivity` shape, `SAVED_ENTITIES_IDLE_TTL_MS` /
  `SAVED_ENTITIES_MAX_SIZE` bounds, eviction, reload/purge commands.
- [security-controller.md](security-controller.md) — the guards that consume
  these fetches.
- [repositories.md](../interfaces/repositories.md) — the `*_RepositoryInt`
  contracts resolved via `requireModule`.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
