# collections.env — infra-plane MongoDB database & collection names

Consumed by `MongoDBModule_EnvLoader` together with `mongodb.env`; all
five are required when `MONGO_DB_USE=true`.

| Variable | Value | Why |
|---|---|---|
| `INFRASTRUCTURE_DATA_BASE_NAME` | `infra_plane_db` | Database name; the `infra_plane_` prefix keeps the namespace attributable when several services share one mongod (matches the repo's `env-presets/` convention). |
| `SERVICES_COLLECTION_NAME` | `infra_plane_services` | Registered-service documents. |
| `CONFIGS_COLLECTION_NAME` | `infra_plane_configs` | Remote configuration documents. |
| `SERVICES_REPORTS_COLLECTION_NAME` | `infra_plane_service_reports` | Service report documents. |
| `TOKENS_COLLECTION_NAME` | `infra_plane_tokens` | Issued token records. |

Change all five together if the deployment already uses different names —
they are arbitrary strings, but keep them consistent with any existing
data on the target mongod.
