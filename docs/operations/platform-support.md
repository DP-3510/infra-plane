# Platform support

What is verified, what is merely possible, and what is not claimed for the
current `2.0.0-beta-01` development line. infra-plane is a Java 21 Spring
Boot service backed by MongoDB; core's own platform constraints (interactive
terminal raw mode, file-logging filenames, Docker TTY expectations) apply
unchanged and are documented in the core repository at
`core/docs/operations/platform-support.md` (and the version-scoped
`core/docs/2.0.0/platform-support.md`). The version-scoped infra-plane page
is [../2.0.0/platform-support.md](../2.0.0/platform-support.md).

## Verification matrix

| Platform | Current status | Notes |
| --- | --- | --- |
| Linux, `ubuntu-latest`, Temurin Java 21 | Verified in repository CI | `.github/workflows/ci.yml` `verify` job compiles and tests the service on Ubuntu with Java 21 (`mvn -B -ntp -f ./infra-plane/pom.xml clean verify`); a `docs` job runs the documentation gate on the same runner. |
| macOS and other Unix-like systems | Unverified; not claimed as supported | The enhanced terminal depends on `sh`/`stty`/`/dev/tty`; these systems may work but are not CI-verified. |
| Windows | Not claimed for platform-sensitive features | Basic REST service use may work when the interactive terminal is not started; Windows is not CI-verified and enhanced terminal raw mode is not supported by core. |
| Linux container | Same constraints as the host/runtime environment | Docker does not remove TTY, shell, filename, or filesystem requirements; provide a MongoDB endpoint reachable from the container (see [../guides/integration/docker.md](../guides/integration/docker.md)). |

"Verified" means the repository's automated build/test evidence. It is not a
claim that every Linux distribution, MongoDB deployment, terminal emulator,
shell, filesystem, container runtime, or security policy was tested.

## Java and dependency platform

- Service classes are compiled for Java 21; the build uses the Spring Boot
  `4.2.0` parent BOM (`infra-plane/pom.xml`) and `mongodb-driver-sync`.
- The service requires a reachable MongoDB instance for the MongoDB-backed
  surface; there is no embedded database. `MONGO_DB_USE=false` still boots the
  service in degraded mode (null `MongoClient`, per-request mongo errors — see
  [known-issues.md](known-issues.md)), it is not a supported run mode.
- MongoDB TLS/mTLS follows core's network module settings (`SSL_*`,
  `KEY_STORE_*`, `TRUST_STORE_*`), which are Phase-2 variables — they apply
  only when `MAIN_MODULE_CORE_AUTO_START=true`; `MongoDBSetter` reuses the
  `NetworkModule` SSL configuration for the MongoDB connection when present
  and connects without TLS otherwise.

## Interactive terminal behavior

The terminal is provided by core and is Unix-specific in its enhanced mode
(raw mode via `sh -c "stty ... < /dev/tty"`). When no interactive console is
attached — detached containers, piped stdin, CI — the terminal falls back
to simple mode or is effectively absent, and the REST API remains fully
usable. Run the container with `-it` (or compose `tty: true` /
`stdin_open: true`) when interactive terminal use is needed.

## File-logging filenames and filesystem behavior

File logging is optional and disabled by default (`FILE_LOGGING_*` family,
Phase 1). When enabled, core writes a two-level session tree
(`<base>/<app-session>/<date-session>/`, active dir `current-run`) with
portable filenames; the process user must be able to create, write, rename,
and scan entries below `FILE_LOGGING_BASE_DIRECTORY`.

## MongoDB connectivity expectations

- `MONGO_DB_HOST`/`MONGO_DB_PORT` must be reachable from the service for the
  MongoDB-backed surface to work; repositories resolve collections **per call**
  (lazy self-healing probe), so an unreachable MongoDB does not fail startup —
  calls fail per-request in degraded mode instead.
- Authentication is enabled with `MONGO_DB_AUTH=true` plus the
  `MONGO_DB_AUTH_*` secrets (environment or Vault); see
  [../guides/getting-started.md](../guides/getting-started.md).
- Collection names are operator-chosen via the `*_COLLECTION_NAME`
  variables; the service probes collection existence per repository call and
  does not create missing databases or collections implicitly — provision
  them beforehand, though a namespace created after boot resolves on the next
  call without a restart. `$ mongo-status` reports the live per-collection
  state.

## No parity claim

This documentation pass does not add Windows or macOS CI and does not
redesign filenames, raw-mode terminal handling, path separators,
permissions, signal behavior, or filesystem semantics. Do not infer feature
parity from the fact that the service is a JVM application. Future platform
support must be verified and documented separately.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-19
