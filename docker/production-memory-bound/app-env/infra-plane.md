# infra-plane.env — infra-plane-owned tuning knobs

Consumed by `InfraPlanePerformanceModuleBuilder`
(`infra-plane/builders/env/modules/`).

| Variable | Value | Why |
|---|---|---|
| `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` | `600000` | Builder default (10 min): saved-entity cache entries idle longer than this are evicted — bounds the cache on a small heap. |
| `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` | `2000` | Reduced vs the 10000 default: caps the in-memory saved-entity cache at 2000 entries to leave heap headroom for request handling on a 2 g heap. |
| `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` | `250` | Repository chunking size for universal reads/writes; reduced vs the 1000 default so each batch stays small (must be >= 1 — an out-of-range value fails the whole build). |
| `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` | `500` | Default page size for the universal time-range scan endpoints when the request omits `limit`; below the 1000 default so each scan page stays small on a constrained heap (must be >= 1). |
