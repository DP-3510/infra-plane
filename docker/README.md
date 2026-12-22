# infra-plane docker assets

Container images and production deployment definitions for the DP-3510
ecosystem are maintained in the **`docker-images`** repository — that repo owns
the real, release-built images and environment overlays. This directory keeps
repository-local docker assets only: deployable-app compose templates and
environment examples that mirror the code, plus notes. Do not commit built
images, secrets, or environment files with real values.

## `java-21/` — service deployment template

`docker/java-21/` is a `docker compose` template for running the infra-plane
fat jar (`infra-plane-2.0.0-beta-01-SNAPSHOT.jar`, produced by
`mvn -f infra-plane/pom.xml clean verify` → spring-boot repackage) on
`eclipse-temurin:21-jre`.

Usage:

```bash
cd docker/java-21
cp .env.example .env                      # fill in host paths/ports/uid/gid
for f in infra-plane-env/*.env.example; do
  cp "$f" "${f%.example}"
done                                       # edit the *.env copies as needed
docker compose -f docker-compose.yml up -d
```

Layout:

- `docker-compose.yml` — single `infra-plane` service: `eclipse-temurin:21-jre`,
  `user: "${UID}:${GID}"`, `tty`/`stdin_open` (the terminal module is
  interactive), `env_file` list, `app` + `logs` volume mounts, optional port
  mapping and external-network static IPv4, entrypoint
  `java ${JAVA_OPTS} -jar ${APP_DATA_PATH}/${JAR_NAME}`.
  The interactive `$` terminal also accepts `$ spring-stop` / `$ spring-start`
  (or the atomic `$ spring-restart`) to bounce the embedded web layer
  (graceful close + relaunch with secret reseed) without recreating the
  container; `$ mongo-status` reports the live MongoDB state.
- `.env.example` — compose-level template variables (host paths, ports,
  uid/gid, `JAR_NAME`).
- `infra-plane-env/*.env.example` — application environment variable groups.
  Every variable is verified against `infra-plane/src/main` loaders/builders
  or core `builders/env/modules/*` at core `1f940de`; full per-variable
  documentation lives in `docs/2.0.0/arguments/` (infra-plane-owned families)
  and the core `docs/2.0.0/arguments/` tree (core-owned families). Each
  template also has a `*.filled.env.example` sibling that sets every
  documented variable to a concrete custom value (`*_IS_CUSTOM=true` for the
  core module families) as a reference example — review it before use, and
  never put real secret values into `secrets.filled.env.example`.

Env groups and their gating:

| File | Variables | Notes |
|------|-----------|-------|
| `main.env` | `MAIN_MODULE_*`, `SERVER_PORT`, `SECURITY_*`, `ROOT_PROTECTION_*` (commented) | `MAIN_MODULE_CORE_AUTO_START` (default `false`) gates the Phase-2 core modules (Vault/Network/Clients); with `false` the REST API binds via embedded Tomcat `server.port` (8080); `SECURITY_*` (`SECURITY_TOKEN_*` knobs + `SECURITY_MODULE_IS_CUSTOM` flag) and `ROOT_PROTECTION_*` are optional core knobs for always-built basic modules |
| `mongodb.env` | `MONGO_DB_USE`, `MONGO_DB_HOST`, `MONGO_DB_PORT`, `MONGO_DB_AUTH` | `MONGO_DB_USE` has no default; `true` makes the whole MongoDB group (this + `collections.env`) required |
| `collections.env` | `INFRASTRUCTURE_DATA_BASE_NAME`, `*_COLLECTION_NAME` ×4 | required when `MONGO_DB_USE=true` |
| `secrets.env` | `MONGO_DB_AUTH_*`, `ADDITIONAL_VAULT_SECRET_*`, core `KEY_STORE_PWD`/`TRUST_STORE_PWD`/`NTW_VAULT_SECRET_*` (commented) | `char[]` secrets, cleared post-boot; vault coordinates required when `VAULT_USE=true` + `MONGO_DB_AUTH=true`; the commented core secrets are consumed only when `SSL_ENABLED=true` (see `network.env`) |
| `vault.env` | `VAULT_*`, commented client-policy subset | Phase-2 only — ignored unless `MAIN_MODULE_CORE_AUTO_START=true`; the commented block documents the client knobs most relevant to the Vault fetch — the full client family lives in `clients.env` |
| `network.env` | `NETWORK_MODULE_*`, `SSL_*`, `mTLS_*`, `KEY_STORE_*`, `TRUST_STORE_*` | Phase-2 only — ignored unless `MAIN_MODULE_CORE_AUTO_START=true`; server-side TLS/mTLS stay off by default and need real PKCS12 stores plus the `secrets.env` passwords when enabled; the listen port stays `MAIN_MODULE_APP_PORT` in `main.env` |
| `clients.env` | `CLIENTS_MODULE_*`, `*_HTTP_CLIENT_*`, `HTTP_REQUESTS_*`/`HTTP_RESPONSE_*`/`HTTP_BODY_READER_*` | Phase-2 only — the shared outbound HTTP client pool (Vault fetch, remote config/report); the SEC-001 trust-all client stays doubly disabled (`BUILD_*` + `OVERRIDE` both required) and would bypass certificate-chain AND hostname/SAN verification if ever enabled |
| `infra-plane.env` | `INFRA_PLANE_SAVED_ENTITIES_*`, `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`, `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` | optional, all-or-nothing fallback to defaults |
| `file-logging.env` | `FILE_LOGGING_*`, `DEBUGGING_MODULE_*`, `TERMINAL_PROGRESS_*` (latter two commented) | `FILE_LOGGING_BASE_DIRECTORY` should point inside the mounted logs volume; `DEBUGGING_MODULE_*` console toggles and `TERMINAL_PROGRESS_*` are optional core knobs for always-built basic modules |
| `execution.env` | `EXECUTION_MODULE_*` | core execution engine — always built; saved-entities workloads run through it |
| `perf.env` | `PERF_*`, `PERFORMANCE_MODULE_*` | performance tuning + stats logging — always built |

Each row above also has a `*.filled.env.example` sibling (same family, every
documented variable set to a concrete custom value) listed next to its
template in `infra-plane-env/`; treat the filled files as reviewed reference
examples only — secrets must never carry real values.

The env groups above cover the full core-owned env surface
(`MAIN_MODULE_*`, `SECURITY_*`, `ROOT_PROTECTION_*`, `DEBUGGING_MODULE_*`,
`FILE_LOGGING_*`, `TERMINAL_PROGRESS_*`, `NETWORK_MODULE_*`/`SSL_*`/`mTLS_*`/
`KEY_STORE_*`/`TRUST_STORE_*`, the `*_HTTP_CLIENT_*`/`HTTP_REQUESTS_*`/
`HTTP_RESPONSE_*`/`HTTP_BODY_READER_*` client family, `VAULT_*`,
`EXECUTION_MODULE_*`, `PERF_*`/`PERFORMANCE_MODULE_*`, and the core secret
keys). Per-variable semantics — types, defaults, and validation gates — are
documented in the core repository's `docs/2.0.0/arguments/` tree; consult it
before changing a value.

Related examples: `expl/environment/` holds scenario-level env examples
(minimal Mongo, auth, vault, file logging, performance); `expl/` documents the
operator-facing usage of the same variables.

## `env-presets/` — quick scenario presets

`docker/env-presets/` holds ready-to-use scenario presets for fast deployment:
each subdirectory (`minimal`, `mongo-auth`, `vault`, `full`, `secured`,
`debugging`, `performance`, `execution`, `dev-trust-all`) contains the
eleven `.env` files the compose `env_file` list references — the full
`java-21` `infra-plane-env/` naming layout including `network.env` and
`clients.env` (the Phase-2 core module knobs) — pre-filled for that need.
Presets that need the client policy mirror it inside `vault.env` as well;
keep the two files in sync when editing either one (compose applies
`clients.env` after `vault.env`). Deploy by copying the files over
`java-21/infra-plane-env/`:

```bash
cd docker/java-21
cp ../env-presets/<preset>/*.env infra-plane-env/
docker compose up -d
```

See `env-presets/README.md` for the scenario table, per-preset edit checklist,
and secrets warnings. `dev-trust-all` builds core's insecure trust-all HTTP
client — development only, never production: it bypasses both
certificate-chain and HTTPS hostname/SAN verification on outbound calls.

## `production-*/`, `development/` — full deployment presets

Full self-contained deployment presets following the ecosystem convention
(quant-research-engine `docker/`): each directory carries its own
`docker-compose.yml`, a container-level `.env`, and the **complete** env
surface split into per-concern files — `core-env/` (one file per core module
family) and `app-env/` (infra-plane-owned variables) — every `.env` with a
sibling `.md` explaining why each value was chosen.

| Preset | Profile | When to use |
|--------|---------|-------------|
| `production-balanced/` | `-Xmx4g`, full Phase-2 bootstrap, `ALL_IN_ONE` file logging, ecosystem-aligned core-env values | Default production host |
| `production-memory-bound/` | `-Xmx2g`, tighter heap bands (60/80), reduced caches, lower `EXECUTION_MODULE_*` ceilings — aligned with the ecosystem memory-bound preset | RAM-constrained hosts |
| `development/` | `-Xmx2g`, verbose debug outputs, `ALL_IN_ONE` file logging, terminal capture | Local/dev iteration |

```bash
cd docker/<preset>
# 1. create host dirs + copy the jar (see the preset README.md "Deploy")
# 2. fill placeholders: MONGO_DB_HOST, MONGO_DB_AUTH_* (or enable Vault —
#    see app-env/secrets.md / core-env/vault.md)
docker compose up -d
```

These presets assume `MAIN_MODULE_CORE_AUTO_START=true` (full bootstrap:
network module binds `MAIN_MODULE_APP_PORT`, Phase-2 modules available). For
the embedded-Tomcat fallback (`server.port`) use the `java-21/` template
instead.
