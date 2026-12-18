# Running infra-plane in a container

> **Status: partially planned.** The `docker/java-21` deployment template for
> infra-plane is step `docker-02` of the core-2.0-release plan and has not
> landed yet. This page documents what exists today and what the template
> will provide; it will be updated when `docker-02` lands.

## What exists today

- `docker/README.md` (repository root) is a stub: container images and
  deployment environment templates for the DP-3510 ecosystem are maintained
  in the **`docker-images`** repository; this directory keeps repository-local
  docker notes only. Do not commit built images, secrets, or env files with
  real values.
- `expl/environment/infra-plane-performance.env.example` — the optional
  `INFRA_PLANE_*` performance knobs as a commented env template.
- The service itself is a plain Spring Boot fat jar
  (`infra-plane/target/infra-plane-<version>.jar`, Java 21) — any
  `eclipse-temurin:21` image can run it.

## Requirements a container deployment must satisfy

Verified against the boot path and core platform constraints:

- **MongoDB reachable from the container** — `MONGO_DB_HOST`/`MONGO_DB_PORT`
  must resolve inside the container network; there is no embedded fallback
  (see [../getting-started.md](../getting-started.md)).
- **Provision the namespace beforehand** — the service checks database and
  collection existence at startup and does not create missing collections
  implicitly.
- **Env vars** — the full set is the 17 infra-plane-owned variables plus the
  core families; see [../configuration.md](../configuration.md) and
  [../../reference/configuration/README.md](../../reference/configuration/README.md).
  Secret variables (`MONGO_DB_AUTH_*`, `ADDITIONAL_VAULT_*`, `KEY_STORE_PWD`,
  `TRUST_STORE_PWD`) must come from the environment or Vault — never bake
  them into the image.
- **Interactive terminal needs a TTY** — the core terminal uses raw mode via
  `sh`/`stty`/`/dev/tty` (Unix-only). Run with `docker run -it` or compose
  `tty: true` + `stdin_open: true` when you want the `$` prompt; without a
  TTY the REST API remains fully usable (see
  [../../operations/platform-support.md](../../operations/platform-support.md)).
- **Port** — with `MAIN_MODULE_CORE_AUTO_START=true` the API binds
  `MAIN_MODULE_APP_PORT` (default `8080`); otherwise Spring Boot's
  `server.port` applies.

## Planned: `docker/java-21` template (docker-02)

The pending template will add `docker/java-21/` with a `docker-compose.yml`
(`eclipse-temurin:21` image, env_file groups mirroring the variable families,
uid/gid, tty, volume/ports/network placeholders, fat-jar command) and
`.env.example` files under `infra-plane-env/` split by family
(`main`, `mongodb`, `collections`, `secrets`, `vault`, `infra-plane`,
`file-logging`, `execution`, `perf`). Real images stay in the `docker-images`
repository — the template documents expected wiring, it is not a published
image.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
