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
  or core `builders/env/modules/*` at core `db1d491`; full per-variable
  documentation lives in `docs/2.0.0/arguments/` (infra-plane-owned families)
  and the core `docs/2.0.0/arguments/` tree (core-owned families). Each
  template also has a `*.filled.env.example` sibling that sets every
  documented variable to a concrete custom value (`*_IS_CUSTOM=true` for the
  core module families) as a reference example — review it before use, and
  never put real secret values into `secrets.filled.env.example`.

Env groups and their gating:

| File | Variables | Notes |
|------|-----------|-------|
| `main.env` | `MAIN_MODULE_*`, `SERVER_PORT`, `SECURITY_*` (commented) | `MAIN_MODULE_CORE_AUTO_START` (default `false`) gates the Phase-2 core modules (Vault/Network/Clients); with `false` the REST API binds via embedded Tomcat `server.port` (8080); `SECURITY_*` (`SECURITY_TOKEN_*` knobs + `SECURITY_MODULE_IS_CUSTOM` flag) are optional core SecurityModule settings |
| `mongodb.env` | `MONGO_DB_USE`, `MONGO_DB_HOST`, `MONGO_DB_PORT`, `MONGO_DB_AUTH` | `MONGO_DB_USE` has no default; `true` makes the whole MongoDB group (this + `collections.env`) required |
| `collections.env` | `INFRASTRUCTURE_DATA_BASE_NAME`, `*_COLLECTION_NAME` ×4 | required when `MONGO_DB_USE=true` |
| `secrets.env` | `MONGO_DB_AUTH_*`, `ADDITIONAL_VAULT_SECRET_*` | `char[]` secrets, cleared post-boot; vault coordinates required when `VAULT_USE=true` + `MONGO_DB_AUTH=true` |
| `vault.env` | `VAULT_*`, `HTTP_REQUESTS_*`/`HTTP_RESPONSE_*`/`HTTP_BODY_READER_*`/`CLIENTS_MODULE_IS_CUSTOM` (client-policy vars commented) | Phase-2 only — ignored unless `MAIN_MODULE_CORE_AUTO_START=true`; the commented client-policy block tunes core's shared HTTP client used by the Vault fetch |
| `infra-plane.env` | `INFRA_PLANE_SAVED_ENTITIES_*`, `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` | optional, all-or-nothing fallback to defaults |
| `file-logging.env` | `FILE_LOGGING_*`, `TERMINAL_PROGRESS_*` (commented) | `FILE_LOGGING_BASE_DIRECTORY` should point inside the mounted logs volume; `TERMINAL_PROGRESS_*` tunes the core progress UI mirrored by terminal capture |
| `execution.env` | `EXECUTION_MODULE_*` | core execution engine — always built; saved-entities workloads run through it |
| `perf.env` | `PERF_*`, `PERFORMANCE_MODULE_*` | performance tuning + stats logging — always built |

Each row above also has a `*.filled.env.example` sibling (same family, every
documented variable set to a concrete custom value) listed next to its
template in `infra-plane-env/`; treat the filled files as reviewed reference
examples only — secrets must never carry real values.

Core-owned families not listed above (`DEBUGGING_MODULE_*`, `ROOT_PROTECTION_*`,
network `SSL_*`/`KEY_STORE_*`/`TRUST_STORE_*`, clients `*_HTTP_CLIENT_*` /
`HTTP_REQUESTS_*`) are documented in the core repository's
`docker/java-21/core-env/` examples and `docs/2.0.0/arguments/` tree; add them
to a local `env_file` override when needed.

Related examples: `expl/environment/` holds scenario-level env examples
(minimal Mongo, auth, vault, file logging, performance); `expl/` documents the
operator-facing usage of the same variables.

## `env-presets/` — quick scenario presets

`docker/env-presets/` holds ready-to-use scenario presets for fast deployment:
each subdirectory (`minimal`, `mongo-auth`, `vault`, `full`, `secured`,
`debugging`, `performance`, `execution`, `dev-trust-all`) contains the nine
`.env` files matching the `java-21` compose `env_file` entries, pre-filled for
that need. Deploy by copying the files over `java-21/infra-plane-env/`:

```bash
cd docker/java-21
cp ../env-presets/<preset>/*.env infra-plane-env/
docker compose up -d
```

See `env-presets/README.md` for the scenario table, per-preset edit checklist,
and secrets warnings. `dev-trust-all` builds core's insecure trust-all HTTP
client — development only, never production.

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
