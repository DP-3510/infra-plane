# mongodb.env — infra-plane MongoDBModule

Consumed by `MongoDBModule_EnvLoader` (`infra-plane/loaders/env/`).

| Variable | Value | Why |
|---|---|---|
| `MONGO_DB_USE` | `true` | Enables the MongoDB-backed repositories; there is no embedded fallback, so the service needs a reachable MongoDB. |
| `MONGO_DB_HOST` | `localhost` | **Placeholder — replace before deploy.** Works when mongod runs inside the container or the container shares the host network; for a MongoDB on the docker host use `host.docker.internal` (with `extra_hosts: host.docker.internal:host-gateway`) or the host's LAN IP. |
| `MONGO_DB_PORT` | `27017` | Standard MongoDB port; must parse as a valid port. |
| `MONGO_DB_AUTH` | `true` | Production posture: authenticate to MongoDB. When `true`, `MONGO_DB_AUTH_DATA_BASE`/`USER`/`PWD` in `app-env/secrets.env` become mandatory. |
