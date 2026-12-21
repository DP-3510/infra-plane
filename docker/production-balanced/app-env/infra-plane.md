# infra-plane.env — infra-plane application performance knobs

Consumed by `InfraPlanePerformanceModuleBuilder` (L2 environment-data
stage). The five variables are parsed together — if **any** fails or is
out of range, the whole group falls back to defaults (non-fatal).

| Variable | Value | Why |
|---|---|---|
| `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` | `900000` | 15 min idle TTL for the `Saved*` entity caches — longer than the 600000 ms (10 min) default so warm entities survive normal request gaps on a production service without pinning stale data indefinitely. |
| `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` | `5000` | Bounded cache size per `Saved*` entity type — below the 10000 default to cap heap on a 4 g JVM while still covering typical working sets; `-1` would mean unlimited (never use in production). |
| `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` | `500` | Chunk size for the universal repository's many-operations — below the 1000 default for smaller MongoDB round-trips and bounded per-batch memory on a balanced host; must be `>= 1`. |
| `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` | `2000` | Default page size for the universal time-range scan endpoints when the request omits `limit` — above the 1000 default to reduce scan round-trips on a balanced host; must be `>= 1` (request `limit` above 10000 is clamped regardless). |
| `INFRA_PLANE_BINARY_MAX_BYTES` | commented (unset) | Server-side upload cap in bytes for the universal GridFS binary endpoints (`place-binary`); unset uses the 536870912 (512 MiB) builder default. Part of the all-or-nothing group — a set-but-invalid value fails the whole build. |
| `INFRA_PLANE_ADMIN_DATABASES` | commented (unset) | Security allowlist gating `POST /infra-plane/universal/create-collection` — read per request (NOT part of the all-or-nothing group); unset denies every create-collection call (fail-closed). Entries: `*`, `dbName`, or `dbName.collectionName` (comma-separated). |

Values match the repo's filled-example tuning (`expl/environment/
infra-plane-performance.env.example` family and `docker/env-presets/`).
