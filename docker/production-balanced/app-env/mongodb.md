# mongodb.env — infra-plane MongoDB connection

Consumed by `MongoDBModule_EnvLoader` (L2 environment-data stage). All
four variables are required as a group when `MONGO_DB_USE=true` — the
loader is all-or-nothing.

| Variable | Value | Why |
|---|---|---|
| `MONGO_DB_USE` | `true` | infra-plane is a persistence service — MongoDB is its datastore; `false` is only for boot smoke tests. Has no default and must be set explicitly. |
| `MONGO_DB_HOST` | `localhost` | **Operator must set a reachable MongoDB.** `localhost` inside the container reaches only the container itself — use the mongo host IP, a sibling container name on a shared docker network, or `host.docker.internal` (with `extra_hosts: host.docker.internal:host-gateway`) for a mongod on the docker host. |
| `MONGO_DB_PORT` | `27017` | Stock MongoDB port. |
| `MONGO_DB_AUTH` | `true` | Production posture: the MongoDB instance requires authentication. With `true`, `MongoDBSecrets_EnvLoader` requires `MONGO_DB_AUTH_DATA_BASE`/`USER`/`PWD` (env mode) or the Vault document (`VAULT_USE=true`). Set `false` only for a trust-network mongod. |

**Prerequisite:** an external `mongod` (or replica set) reachable from the
container, with an auth database/user created for infra-plane — e.g.
`db.getSiblingDB('admin').createUser({user: '...', pwd: '...', roles: [{role: 'readWrite', db: 'infra_plane_db'}]})`.
