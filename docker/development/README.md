# development — infra-plane docker preset

Local development profile: verbose logging, no MongoDB auth, no Vault, no
TLS, small heap — everything a developer needs to boot the service against
a throwaway MongoDB and iterate.

## Layout

| Path | Contents |
|---|---|
| `.env` | Container-level variables consumed by `docker-compose.yml` (`${VAR}` substitution) — paths, ports, `JAVA_OPTS`. |
| `docker-compose.yml` | Service definition; `env_file` loads every file below in order. |
| `core-env/` | One `.env` per core module builder (`main`, `debugging`, `network`, `clients`, `vault`, `secrets`, `execution`, `performance`, `progress`, `root-protection`, `security`) — the complete L0 surface. |
| `app-env/` | infra-plane-owned surface: `mongodb` (connection), `collections` (database/collection names), `secrets` (MongoDB credentials + Vault coordinates), `infra-plane` (cache/batch tuning). |

Every `.env` has a sibling `.md` (e.g. `main.env` → `main.md`) explaining
why each value was chosen. `docker-compose.yml` has `docker-compose.md`.

## Deploy

```bash
# 1. Create the host directories (literal paths — `source .env` fails
#    because .env defines the read-only shell variable UID)
sudo mkdir -p /opt/infra-plane-dev/{data,logs,tls}
sudo chown -R 1000:1000 /opt/infra-plane-dev

# 2. Start a MongoDB the container can reach, e.g. on the host:
docker run -d --name mongo-dev -p 27017:27017 mongo:7
#    MONGO_DB_HOST=localhost works only with "network_mode: host" in
#    docker-compose.yml (commented) — otherwise use the host IP or
#    host.docker.internal in app-env/mongodb.env.

# 3. Copy the jar into the data mount
cp infra-plane-2.0.0-beta-01-SNAPSHOT.jar /opt/infra-plane-dev/data/

# 4. Fill placeholders (only needed for the features you enable)
#    - app-env/secrets.env  → MONGO_DB_AUTH_*        (when MONGO_DB_AUTH=true)
#    - core-env/secrets.env → KEY_STORE_PWD / TRUST_STORE_PWD (when SSL on)
#    - core-env/vault.env + app-env/secrets.env      (when VAULT_USE=true)

docker compose up -d
docker compose logs -f
```

## Development notes

- **Verbose by design.** `DEBUGGING_MODULE_INFO_OUT_PUT=true` and all
  `FILE_LOGGING_*_OUT_PUT=true` — the console and `/app/logs` show every
  log status including INFO. Expect noise; mute `INFO_OUT_PUT` in
  `core-env/debugging.env` to quiet down.
- **Single log file.** `FILE_LOGGING_MODE=ALL_IN_ONE` writes
  `infra-plane-dev.log` under the logs mount — `tail -f` it while
  iterating. `PER_TYPE`/`MIXED` are one-line changes away.
- **MongoDB auth is off** (`MONGO_DB_AUTH=false`) for zero setup. To flip:
  create the user in MongoDB, set `MONGO_DB_AUTH=true` in
  `app-env/mongodb.env`, fill `MONGO_DB_AUTH_*` in `app-env/secrets.env`.
- **Vault is off** (`VAULT_USE=false`). To flip: set `VAULT_USE=true` +
  endpoint in `core-env/vault.env`, uncomment `ADDITIONAL_VAULT_SECRET_*`
  in `app-env/secrets.env`, and (for MongoDB auth via Vault) leave
  `MONGO_DB_AUTH_*` empty — the Vault document supplies them.
- **TLS/mTLS are off** (`SSL_ENABLED=false`, `mTLS_ENABLED=false`). Store
  paths point at `/app/tls/` — the read-only `APP_TLS_PATH` mount; drop
  real PKCS12 stores into `${APP_ROOT_PATH}/tls` on the host and set the
  passwords in `core-env/secrets.env` to enable.
- **`MAIN_MODULE_CORE_AUTO_START=true`** is required — it builds the
  Phase-2 core modules (network/clients/vault) so the REST API binds
  `MAIN_MODULE_APP_PORT=8080`, published as `APP_NET_PORT`.
- **`MAIN_MODULE_FAILSAFE_MODE=true`** engages core's bootstrap-failure
  keep-alive: on a failed core bootstrap the non-daemon terminal stays
  usable for the operator while the lifecycle remains `FAILED`, and
  `status != 0` shutdowns are suppressed while the bootstrap window is
  open (core@1f940de survivable-shutdown modes; re-read at
  failure/shutdown time). Whenever either survivable flag parses true,
  core also engages the non-daemon `jvm-liveness-sentinel` thread at
  bootstrap (30 s poll; exits only on shutdown/interrupt and never
  initiates shutdown itself).
- **`$ spring-stop` / `$ spring-start` / `$ spring-restart`** bounce the
  embedded web layer at runtime — graceful context close (in-flight requests
  drain) then a full relaunch with secret reseed (`$ spring-restart` does both
  atomically) — without recreating the container; handy for iterating on
  Vault-backed secrets or recovering a wedged web context. `$ mongo-status`
  reports the live MongoDB module and per-collection state when mongo calls
  start failing.
- Quick env-only presets (no compose) live in `docker/env-presets/` — see
  its `README.md`; the `debugging` preset there matches this verbosity.
