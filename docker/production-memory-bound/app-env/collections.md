# collections.env — MongoDB namespace layout

Consumed by `MongoDBModule_EnvLoader`; all five names are required as a
group when `MONGO_DB_USE=true`.

| Variable | Value | Why |
|---|---|---|
| `INFRASTRUCTURE_DATA_BASE_NAME` | `infra_plane_db` | Database that holds every infra-plane collection; prefixed to stay attributable when several services share one MongoDB instance. |
| `SERVICES_COLLECTION_NAME` | `infra_plane_services` | Registered service definitions. |
| `CONFIGS_COLLECTION_NAME` | `infra_plane_configs` | Remote configuration documents the service loads at runtime. |
| `SERVICES_REPORTS_COLLECTION_NAME` | `infra_plane_service_reports` | Service health/status reports. |
| `TOKENS_COLLECTION_NAME` | `infra_plane_tokens` | Issued access tokens; keeping it in the same database keeps the namespace self-contained. |
