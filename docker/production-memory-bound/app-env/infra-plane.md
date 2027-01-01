# infra-plane.env — infra-plane-owned tuning knobs

Consumed by `InfraPlanePerformanceModuleBuilder`
(`infra-plane/builders/env/modules/`).

| Variable | Value | Why |
|---|---|---|
| `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` | `600000` | Builder default (10 min): saved-entity cache entries idle longer than this are evicted — bounds the cache on a small heap. |
| `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` | `2000` | Reduced vs the 10000 default: caps the in-memory saved-entity cache at 2000 entries to leave heap headroom for request handling on a 2 g heap. |
| `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` | `250` | Repository chunking size for universal reads/writes; reduced vs the 1000 default so each batch stays small (must be >= 1 — an out-of-range value fails the whole build). |
| `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` | `500` | Default page size for the universal time-range scan endpoints when the request omits `limit`; below the 1000 default so each scan page stays small on a constrained heap (must be >= 1). |
| `INFRA_PLANE_BINARY_MAX_BYTES` | commented (unset) | Server-side upload cap in bytes for the universal GridFS binary endpoints (`place-binary`); unset uses the 536870912 (512 MiB) builder default. Part of the all-or-nothing group — a set-but-invalid value fails the whole build. |
| `INFRA_PLANE_ADMIN_DATABASES` | commented (unset) | Security allowlist gating `POST /infra-plane/universal/create-collection` — read per request (NOT part of the all-or-nothing group); unset denies every create-collection call (fail-closed). Entries: `*`, `dbName`, or `dbName.collectionName` (comma-separated). |
| `INFRA_PLANE_COLLECTION_CACHE_TTL_MS` / `INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE` | commented (unset) | Bounds for `MongoCollectionFactory`'s positive namespace-existence cache (defaults 300000 ms / 4096, `-1` = unlimited). Part of the all-or-nothing group. |
| `INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS` | commented (unset) | Minimum interval between amortized eviction sweeps inside each `Saved*` store (default 1000). Part of the all-or-nothing group. |
| `INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST` / `INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST` | commented (unset) | Request-cardinality caps on universal id-list / document-list bodies (defaults 10000 / 1000). Part of the all-or-nothing group. |
| `INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES` | commented (unset) | Cap on the `indexes` list in `create-collection` requests (default 64). Part of the all-or-nothing group. |
| `INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE` | commented (unset) | Bound on the ensured-scan-index marker/warning sets (default 1024, `-1` = unlimited). Part of the all-or-nothing group. |
| `INFRA_PLANE_MANAGEMENT_WRITERS` | commented (unset) | Fail-closed allowlist gating management `place`/`replace-by-id`/`remove-by-id` writes on the four fixed collections — comma-separated service ids, exact match — no wildcard; unset denies every management write. Read per request (NOT part of the all-or-nothing group). |
| `INFRA_PLANE_SCAN_INDEX_POLICY` / `INFRA_PLANE_SCAN_INDEX_FIELDS` | commented (unset) | Scan-index ensure gate: `auto`/`allowlist`/`never` (unset = `allowlist`) plus the verbatim `timeField` whitelist. Read per request (NOT part of the all-or-nothing group). |
