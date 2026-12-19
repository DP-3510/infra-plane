# Platform support — `2.0.0-beta-01-SNAPSHOT`

infra-plane is a Java 21 Spring Boot service backed by MongoDB. This page describes what is
verified, what is merely possible, and what is not claimed for the current development
artifact. Core's own platform constraints (interactive terminal raw mode, file-logging
filenames, Docker TTY expectations) apply unchanged and are documented in the core
`docs/2.0.0/platform-support.md`; this page covers the service-specific surface.

## Verification matrix

| Platform | Current status | Notes |
| --- | --- | --- |
| Linux, `ubuntu-latest`, Temurin Java 21 | Verified in repository CI intent | CI compiles, tests, and docs-gates the service on Ubuntu with Java 21 (see `.github/workflows/ci.yml`: `verify`, `docs`, `vulnerability-scan` jobs). |
| macOS and other Unix-like systems | Unverified; not claimed as supported | The enhanced terminal depends on `sh`/`stty`/`/dev/tty`; these systems may work but are not CI-verified. |
| Windows | Not claimed for platform-sensitive features | Basic REST service use may work when the interactive terminal is not started; Windows is not CI-verified and enhanced terminal raw mode is not supported by core. |
| Linux container | Same constraints as the host/runtime environment | Docker does not remove TTY, shell, filename, or filesystem requirements; provide a MongoDB endpoint reachable from the container. |

"Verified" means the repository's automated build/test evidence. It is not a claim that
every Linux distribution, MongoDB deployment, terminal emulator, shell, filesystem,
container runtime, or security policy was tested.

## Java and dependency platform

- Service classes are compiled for Java 21; the build uses Spring Boot `4.2.0` and
  `mongodb-driver-sync`.
- The service requires a reachable MongoDB instance; there is no embedded database.
- MongoDB TLS/mTLS follows core's network module settings (`SSL_*`, `KEY_STORE_*`,
  `TRUST_STORE_*` environment variables); see the core `docs/2.0.0/arguments/` tree.

## Interactive terminal behavior

The terminal is provided by core and is Unix-specific in its enhanced mode (raw mode via
`sh -c "stty ... < /dev/tty"`). When no interactive console is attached — detached
containers, piped stdin, CI — the terminal falls back to simple mode or is effectively
absent, and the REST API remains fully usable. Run the container with `-it` (or compose
`tty: true`/`stdin_open: true`) when interactive terminal use is needed. See
[docker/](../../docker/README.md) for the deployment templates.

## File-logging filenames and filesystem behavior

File logging is optional and disabled by default. When enabled, core `2.0.0` writes a
two-level session tree (`<base>/<app-session>/<date-session>/`, active dir `current-run`)
with portable filenames; the `1.5.x` flat layout is not migrated. The process user must be
able to create, write, rename, and scan entries below `FILE_LOGGING_BASE_DIRECTORY`.
Details: [migration.md](migration.md) §3 and the core `docs/2.0.0/platform-support.md`.

## MongoDB connectivity expectations

- `MONGO_DB_HOST`/`MONGO_DB_PORT` must be reachable from the service for the
  MongoDB-backed surface to work; the driver connects lazily per operation and
  repositories resolve collections **per call**, so the context still boots when
  MongoDB is unreachable — calls then fail per-request with clean errors
  (degraded mode, not a startup failure; see
  [known-issues.md](known-issues.md)).
- Authentication is enabled with `MONGO_DB_AUTH=true` plus the `MONGO_DB_AUTH_*` secrets
  (environment or Vault); see [getting-started.md](getting-started.md) §7.
- Collection names are operator-chosen via the `*_COLLECTION_NAME` variables; the
  service probes database and collection existence **per repository call** and does
  not create missing databases or collections implicitly — provision them beforehand,
  though a namespace created after boot becomes reachable on the next call without a
  restart (at the cost of a live metadata probe per call). `$ mongo-status` reports
  the live `EXISTS`/`MISSING`/`UNKNOWN`/`SKIPPED` state per collection.

## No parity claim

This initiative does not add Windows or macOS CI and does not redesign filenames,
raw-mode terminal handling, path separators, permissions, signal behavior, or filesystem
semantics. Do not infer feature parity from the fact that the service is a JVM
application. Future platform support must be verified and documented separately.
