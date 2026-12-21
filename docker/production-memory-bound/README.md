# production-memory-bound — infra-plane docker preset

Profile for RAM-constrained hosts: small VMs, many co-located services, or
shared dev boxes where the JVM heap is the binding constraint. The service
gets a 2 g heap (`JAVA_OPTS=-Xmx2g -Xms512m`), tighter performance
thresholds, reduced saved-entity caches, a smaller
`INFRA_PLANE_UNIVERSAL_BATCH_SIZE`/`INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`,
and lower `EXECUTION_MODULE_*`
ceilings than `production-balanced` — all aligned with the ecosystem
`production-memory-bound` preset convention.

## Layout

| Path | Contents |
|---|---|
| `.env` | Container-level variables consumed by `docker-compose.yml` (`${VAR}` substitution) — paths, ports, `JAVA_OPTS`. |
| `docker-compose.yml` | Service definition; `env_file` loads every file below in order. |
| `core-env/` | One `.env` per core module builder (`main`, `debugging`, `network`, `clients`, `vault`, `secrets`, `execution`, `performance`, `progress`, `root-protection`, `security`) — the complete L0 surface. |
| `app-env/` | infra-plane-owned surface: `mongodb` (connection), `collections` (namespace names), `secrets` (MongoDB credentials + Vault pointers), `infra-plane` (cache/batch tuning). |

Every `.env` has a sibling `.md` (e.g. `main.env` → `main.md`) explaining
why each value was chosen. `docker-compose.yml` has `docker-compose.md`.

## Deploy

```bash
# 1. Create the host directories (see .env for APP_ROOT_PATH)
sudo mkdir -p /opt/infra-plane/{data,logs,tls}
sudo chown -R 1000:1000 /opt/infra-plane

# 2. Build the fat jar and copy it into the data mount
mvn -B -ntp -f infra-plane/pom.xml clean verify
cp infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar /opt/infra-plane/data/

# 3. Fill placeholders
#    - app-env/mongodb.env   → MONGO_DB_HOST (reachable from the container)
#    - app-env/secrets.env   → MONGO_DB_AUTH_DATA_BASE / USER / PWD
#    (or switch to Vault mode — see core-env/vault.md / app-env/secrets.md)

# 4. Provision MongoDB beforehand — the service probes database and
#    collection existence per repository call and does not create them
#    implicitly. Create the database/collections named in
#    app-env/collections.env and the user referenced in app-env/secrets.env
#    (a namespace created after boot resolves on the next call without a
#    restart; verify with $ mongo-status).

# 5. Start
docker compose up -d
```

The REST API is published on `${APP_NET_PORT}:${CONTAINER_PORT}` (8080:8080
by default). The container keeps an interactive TTY for the `$` command
loop; the API works without one. `$ spring-stop` / `$ spring-start` /
`$ spring-restart` bounce the embedded web layer at runtime (graceful close,
then relaunch with secret reseed — `$ spring-restart` does both atomically)
without recreating the container. `$ mongo-status` reports the live MongoDB
module and per-collection state.

## Profile-specific notes

- Heap is capped at 2 g — do not raise `JAVA_OPTS` without revisiting
  `core-env/performance.env` thresholds and `app-env/infra-plane.env`
  cache sizes.
- `EXECUTION_MODULE_*` ceilings are lower than `production-balanced`
  (`execution.md`: 4 concurrent / 4 workloads / 2 parallel per workload,
  queue 512, 15 s drain); the memory savings also come from the 2 g heap,
  `PERF_MAX_WORKER_THREADS=8`, reduced saved-entity caches,
  `INFRA_PLANE_UNIVERSAL_BATCH_SIZE=250` / `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE=500`
  (`infra-plane.md`), and tighter
  heap thresholds. Shared core-env values follow the ecosystem
  `production-memory-bound` preset convention.
- SSL/mTLS are off (`network.env`); terminate TLS at a reverse proxy if
  the API must be exposed beyond a trusted network.
- Secrets are env-var placeholders (`REPLACE_ME`) — never commit real
  values; see `core-env/secrets.md` / `app-env/secrets.md`.
