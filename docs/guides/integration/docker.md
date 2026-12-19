# Running infra-plane in a container

infra-plane ships a `docker compose` deployment template at
`docker/java-21/` that runs the service fat jar on `eclipse-temurin:21-jre`.
This page describes that template and the requirements it encodes.

## What exists today

- `docker/java-21/docker-compose.yml` — single `infra-plane` service:
  `eclipse-temurin:21-jre` image, `user: "${UID:-1000}:${GID:-1000}"`,
  `tty: true` + `stdin_open: true` (the core terminal is interactive),
  optional `env_file` entries (each `required: false` so `docker compose
  config` is valid before local copies exist), `app` + `logs` volume mounts,
  an optional port mapping (`${APP_NET_PORT:-8080}:${CONTAINER_PORT:-8080}`),
  an optional external-network static IPv4 block, and the entrypoint
  `java ${JAVA_OPTS:-} -jar ${APP_DATA_PATH:-/app/data}/${JAR_NAME:-infra-plane-2.0.0-beta-01-SNAPSHOT.jar}`.
- `docker/java-21/.env.example` — compose-level variables (host paths,
  ports, uid/gid, `JAR_NAME`).
- `docker/java-21/infra-plane-env/*.env.example` — eleven application
  environment groups, one per variable family: `main`, `mongodb`,
  `collections`, `secrets`, `vault`, `infra-plane`, `file-logging`,
  `execution`, `perf`, `network`, `clients`. Every variable is verified against the
  `infra-plane/src/main` loaders/builders or core `builders/env/modules/*`;
  the per-family gating table lives in `docker/README.md`. Each template has
  a `*.filled.env.example` sibling that sets every documented variable to a
  concrete custom value (`*_IS_CUSTOM=true` for the core module families) —
  review the filled file before use, and never put real secret values into
  `secrets.filled.env.example`.
- `expl/environment/` — scenario-level env examples (`minimal-mongo`,
  `mongo-auth`, `vault-secrets`, `file-logging`, `execution-module`,
  `infra-plane-performance`) for running outside compose.
- `docker/README.md` (repository root) is the boundary note: real container
  images and production deployment definitions are maintained in the
  **`docker-images`** repository; `docker/java-21` is a repository-local
  template, not a published image. Do not commit built images, secrets, or
  env files with real values.

Usage (copy the templates, fill real values, never commit secrets):

```bash
cd docker/java-21
cp .env.example .env
for f in infra-plane-env/*.env.example; do cp "$f" "${f%.example}"; done
docker compose -f docker-compose.yml config   # validate
docker compose -f docker-compose.yml up -d
```

## Requirements a container deployment must satisfy

Verified against the boot path and core platform constraints:

- **MongoDB reachable from the container** — `MONGO_DB_HOST`/`MONGO_DB_PORT`
  must resolve inside the container network; there is no embedded fallback
  (see [../getting-started.md](../getting-started.md)).
- **Provision the namespace beforehand** — the service probes database and
  collection existence **per repository call** and does not create missing
  collections implicitly; a namespace created after boot resolves on the next
  call without a restart (each call pays a live metadata probe — see
  `$ mongo-status` for the live `EXISTS`/`MISSING` state).
- **Env vars** — the full set is the 17 infra-plane-owned variables plus the
  core families; see [../configuration.md](../configuration.md) and
  [../../reference/configuration/README.md](../../reference/configuration/README.md).
  Secret variables (`MONGO_DB_AUTH_*`, `ADDITIONAL_VAULT_*`, `KEY_STORE_PWD`,
  `TRUST_STORE_PWD`) must come from the environment or Vault — never bake
  them into the image.
- **Interactive terminal needs a TTY** — the core terminal uses raw mode via
  `sh`/`stty`/`/dev/tty` (Unix-only). The compose file already sets
  `tty: true` + `stdin_open: true`; keep them when editing the template. The
  REST API remains fully usable without a TTY (see
  [../../operations/platform-support.md](../../operations/platform-support.md)).
- **Port** — with `MAIN_MODULE_CORE_AUTO_START=true` the API binds
  `MAIN_MODULE_APP_PORT` (default `8080`); otherwise Spring Boot's
  `server.port` (the `SERVER_PORT` env in `main.env`) applies.
- **The fat jar must be on the mounted volume** — the entrypoint runs
  `${APP_DATA_PATH}/${JAR_NAME}`; build it first with
  `mvn -B -ntp -f infra-plane/pom.xml clean verify` (the spring-boot repackage
  goal produces `infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar`).

## Related

- [../configuration.md](../configuration.md) — env-var family overview and
  Phase-1/Phase-2 gating.
- [../../reference/configuration/README.md](../../reference/configuration/README.md)
  — consolidated variable reference.
- [../../operations/platform-support.md](../../operations/platform-support.md)
  — TTY, filesystem, and MongoDB platform constraints.
- `docker/README.md` and `docker/java-21/` — the template itself.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-20
