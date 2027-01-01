# infra-plane.env — infra-plane application performance knobs

Consumed by `InfraPlanePerformanceModuleBuilder` (L2 environment-data
stage). The twelve builder knobs are parsed together — if **any** fails or is
out of range, the whole group falls back to defaults (non-fatal).

| Variable | Value | Why |
|---|---|---|
| `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` | `900000` | 15 min idle TTL for the `Saved*` entity caches — longer than the 600000 ms (10 min) default so warm entities survive normal request gaps on a production service without pinning stale data indefinitely. |
| `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` | `5000` | Bounded cache size per `Saved*` entity type — below the 10000 default to cap heap on a 4 g JVM while still covering typical working sets; `-1` would mean unlimited (never use in production). |
| `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` | `500` | Chunk size for the universal repository's many-operations — below the 1000 default for smaller MongoDB round-trips and bounded per-batch memory on a balanced host; must be `>= 1`. |
| `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` | `2000` | Default page size for the universal time-range scan endpoints when the request omits `limit` — above the 1000 default to reduce scan round-trips on a balanced host; must be `>= 1` (request `limit` above 10000 is clamped regardless). |
| `INFRA_PLANE_BINARY_MAX_BYTES` | commented (unset) | Server-side upload cap in bytes for the universal GridFS binary endpoints (`place-binary`); unset uses the 536870912 (512 MiB) builder default. Part of the all-or-nothing group — a set-but-invalid value fails the whole build. |
| `INFRA_PLANE_ADMIN_DATABASES` | commented (unset) | Security allowlist gating `POST /infra-plane/universal/create-collection` — read per request (NOT part of the all-or-nothing group); unset denies every create-collection call (fail-closed). Entries: `*`, `dbName`, or `dbName.collectionName` (comma-separated). |
| `INFRA_PLANE_COLLECTION_CACHE_TTL_MS` / `INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE` | commented (unset) | Bounds for `MongoCollectionFactory`'s positive namespace-existence cache (defaults 300000 ms / 4096, `-1` = unlimited). Part of the all-or-nothing group. |
| `INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS` | commented (unset) | Minimum interval between amortized eviction sweeps inside each `Saved*` store (default 1000). Part of the all-or-nothing group. |
| `INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST` / `INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST` | commented (unset) | Request-cardinality caps on universal id-list / document-list bodies (defaults 10000 / 1000). Part of the all-or-nothing group. |
| `INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES` | commented (unset) | Cap on the `indexes` list in `create-collection` requests (default 64). Part of the all-or-nothing group. |
| `INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE` | commented (unset) | Bound on the ensured-scan-index marker/warning sets (default 1024, `-1` = unlimited). Part of the all-or-nothing group. |
| `INFRA_PLANE_MANAGEMENT_WRITERS` | commented (unset) | Fail-closed allowlist gating management `place`/`replace-by-id`/`remove-by-id` writes on the four fixed collections — comma-separated service ids, exact match — no wildcard; unset denies every management write. Read per request (NOT part of the all-or-nothing group). |
| `INFRA_PLANE_SCAN_INDEX_POLICY` / `INFRA_PLANE_SCAN_INDEX_FIELDS` | commented (unset) | Scan-index ensure gate: `auto`/`allowlist`/`never` (unset = `allowlist`) plus the verbatim `timeField` whitelist. Read per request (NOT part of the all-or-nothing group). |

Values match the repo's filled-example tuning (`expl/environment/
infra-plane-performance.env.example` family and `docker/env-presets/`).
