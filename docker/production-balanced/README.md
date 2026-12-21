# production-balanced — infra-plane docker preset

Default production profile for a host with moderate-to-good RAM, an
external MongoDB, and a typical datacenter link.

## Layout

| Path | Contents |
|---|---|
| `.env` | Container-level variables consumed by `docker-compose.yml` (`${VAR}` substitution) — paths, ports, `JAVA_OPTS`. |
| `docker-compose.yml` | Service definition; `env_file` loads every file below in order. |
| `core-env/` | One `.env` per core module builder (`main`, `debugging`, `network`, `clients`, `vault`, `secrets`, `execution`, `performance`, `progress`, `root-protection`, `security`) — the complete L0 surface. |
| `app-env/` | infra-plane-owned surface: `mongodb.env` (connection), `collections.env` (database/collection names), `secrets.env` (MongoDB credentials / Vault coordinates), `infra-plane.env` (`INFRA_PLANE_*` tuning). |

Every `.env` has a sibling `.md` (e.g. `main.env` → `main.md`) explaining
why each value was chosen. `docker-compose.yml` has `docker-compose.md`.

## Deploy

```bash
# 1. Create the host directories (see .env for APP_ROOT_PATH)
sudo mkdir -p /opt/infra-plane/{data,logs,tls}
sudo chown -R 1000:1000 /opt/infra-plane

# 2. Copy the jar into the data mount
cp infra-plane-2.0.0-beta-01-SNAPSHOT.jar /opt/infra-plane/data/

# 3. Fill placeholders
#    - app-env/mongodb.env  → MONGO_DB_HOST (reachable MongoDB address)
#    - app-env/secrets.env  → MONGO_DB_AUTH_DATA_BASE / USER / PWD
#    (or switch to Vault mode — see core-env/vault.md / app-env/secrets.md)

# 4. Start
docker compose up -d
```

## Prerequisites

- **MongoDB**: an external `mongod` reachable from the container
  (`MONGO_DB_HOST`/`PORT`), with authentication enabled and a user created
  for the `infra_plane_db` database — see `app-env/mongodb.md`.
- **Java 21**: provided by the `eclipse-temurin:21-jre` image.

## Verify

The REST API binds `MAIN_MODULE_APP_PORT=8080` and is published as
`${APP_NET_PORT}` (8080). Check liveness with the status endpoint:

```bash
curl http://localhost:8080/infra-plane/status
```

Interactive `$` commands are available by attaching to the container's
main process (the JVM terminal reads its stdin):

```bash
docker compose attach infra-plane   # or: docker attach infra-plane
```

Detach without stopping the container with `Ctrl-p Ctrl-q` — do NOT use
`docker compose exec ... sh`, which spawns a separate shell with no stdin
to the JVM.

`$ spring-stop` / `$ spring-start` / `$ spring-restart` bounce the embedded
web layer at runtime (graceful close, then relaunch with secret reseed —
`$ spring-restart` does both atomically) without recreating the container —
useful for applying rotated Vault secrets or recovering a wedged web context.
`$ mongo-status` is the first diagnostic when mongo-backed calls start failing.

## Profile-specific notes

- `core-env/execution.md` / `performance.md` — engine and heap tuning.
- `core-env/debugging.md` — `ALL_IN_ONE` file logging into `/app/logs`.
- `app-env/infra-plane.md` — `INFRA_PLANE_*` cache/batch/scan tuning.
- TLS/mTLS and Vault are documented-but-disabled; see `network.env` /
  `vault.env` comments for the enablement path.
