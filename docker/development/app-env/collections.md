# collections.env — infra-plane MongoDB namespace layout

Consumed by `MongoDBModule_EnvLoader`; required as a group when
`MONGO_DB_USE=true`.

| Variable | Value | Why |
|---|---|---|
| `INFRASTRUCTURE_DATA_BASE_NAME` | `infra_plane_db` | Database holding all infra-plane state; the `infra_plane_` prefix keeps it identifiable next to other apps' databases on a shared dev MongoDB. |
| `SERVICES_COLLECTION_NAME` | `infra_plane_services` | Registered services documents. |
| `CONFIGS_COLLECTION_NAME` | `infra_plane_configs` | Remote configuration documents. |
| `SERVICES_REPORTS_COLLECTION_NAME` | `infra_plane_service_reports` | Service report/heartbeat documents. |
| `TOKENS_COLLECTION_NAME` | `infra_plane_tokens` | Issued access tokens. |

All five form an all-or-nothing group: if any one is missing or unparsable
while `MONGO_DB_USE=true`, boot fails — keep the set complete.
