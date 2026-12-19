# mongodb.env — infra-plane MongoDB connection

Consumed by `MongoDBModule_EnvLoader`.

| Variable | Value | Why |
|---|---|---|
| `MONGO_DB_USE` | `true` | No default — must be explicit. `false` is NOT a working "no database" mode (the loader still marks the group loaded and the MongoClient bean fails at startup), so the dev preset keeps it `true` with a local MongoDB. |
| `MONGO_DB_HOST` / `MONGO_DB_PORT` | `localhost` / `27017` | Dev convenience: assumes a MongoDB reachable at the default port. **Inside the container `localhost` is the container itself** — use `network_mode: host` (commented in `docker-compose.yml`) or a host IP / `host.docker.internal` to reach a host-side MongoDB. |
| `MONGO_DB_AUTH` | `false` | No authentication for the dev MongoDB — zero setup. To enable: set `true`, create the user in MongoDB, and fill `MONGO_DB_AUTH_*` in `app-env/secrets.env`. When `VAULT_USE=true` the credentials come from Vault instead. |
