# docker-02 review r1 — docker/java-21 app template

- Step: docker-02 (N5) — `docker/java-21/` compose template + env examples + `docker/README.md` rewrite (supersedes docker-01)
- Stage: implementation review, round 1
- Date: 2026-12-18
- Reviewer verdict: **APPROVED**

## Evidence inspected (all produced independently by this reviewer)

### 1. Compose validity and correctness — VERIFIED

- Ran `docker compose -f docker/java-21/docker-compose.yml config` myself → **EXIT 0**
  (resolved service renders cleanly: image, user `1000:1000`, tty/stdin_open,
  volumes, port `8080:8080`, entrypoint).
- `docker-compose.yml` read in full (52 lines):
  - `image: eclipse-temurin:21-jre` — official Eclipse Temurin tag; JRE is correct
    for a Spring Boot fat jar (spec allows "jdk (or JRE)").
  - `entrypoint: ["sh","-c","java ${JAVA_OPTS:-} -jar ${APP_DATA_PATH:-/app/data}/${JAR_NAME:-infra-plane-2.0.0-beta-01-SNAPSHOT.jar}"]`
    — jar name matches `infra-plane/pom.xml` artifactId `infra-plane` +
    version `2.0.0-beta-01-SNAPSHOT` with spring-boot-maven-plugin repackage
    (default `${artifactId}-${version}.jar`, no custom finalName).
  - `env_file:` lists exactly the 9 `infra-plane-env/*.env` files, all with
    `required: false` long syntax — `config` stays valid before copies exist.
  - `user: "${UID:-1000}:${GID:-1000}"`, `tty: true`, `stdin_open: true`
    (interactive terminal module) — sane.
  - Volumes: `${APP_ROOT_PATH}/app`→`/app/data`, `/logs`→`/app/logs`; optional
    port mapping and commented-out external-network static-ipv4 block —
    deviations from core's template are deliberate and documented in the
    implementer log (bare `config` must exit 0 per acceptance).
- `.env.example` — compose-level placeholders only (`<host-...>`),
  `JAR_NAME` defaulted to the real fat-jar name.

### 2. Every env var grep-verified — NO FABRICATED VARS

Extracted all `KEY=` names from all 9 `infra-plane-env/*.env.example` +
`.env.example` (98 uncommented + commented `INFRA_PLANE_*` ×3) and checked each
against source:

- **infra-plane-owned** — all present in `infra-plane/src/main/java/...`:
  `loaders/env/MongoDBModule_EnvLoader.java` (MONGO_DB_USE/HOST/PORT/AUTH +
  INFRASTRUCTURE_DATA_BASE_NAME + 4 COLLECTION_NAMEs — exact all-or-nothing
  group confirmed at lines ~39-92), `MongoDBSecrets_EnvLoader.java`
  (MONGO_DB_AUTH_{DATA_BASE,USER,PWD}), `AdditionalVaultSecrets_EnvLoader.java`
  (ADDITIONAL_VAULT_SECRET_{PATH,TOKEN}), `builders/env/modules/
  InfraPlanePerformanceModuleBuilder.java` (3× INFRA_PLANE_*).
- **core-owned @646502d** (verified `git rev-parse HEAD` = 646502d) — every var
  present in `core/src/main/java/io/github/dp3510/core/builders/env/modules/`:
  MAIN_MODULE_* ×4 (MainModuleBuilder), MAIN_MODULE_APP_PORT + SERVER_PORT
  (NetworkModuleBuilder + Spring relaxed binding documented in
  docs/2.0.0/arguments/core/README.md:35), VAULT_* ×4 (VaultModuleBuilder),
  FILE_LOGGING_* ×17 (FileLoggingModuleBuilder — incl. CORE_EVENT_*,
  TASK_LOGS_*, TERMINAL_* which core's own docker example lacks),
  EXECUTION_MODULE_* ×13 (ExecutionModuleBuilder — enum values
  FAIL_FAST/CONTINUE_INDEPENDENT/RETRY_ONCE match ExecutionFailurePolicy.java:14-16),
  PERF_* ×33 + PERFORMANCE_MODULE_* ×2 (Performance{,Tuning}ModuleBuilder).
- **Gating claims verified in code**: BASIC_MODULE_KEYS vs
  ADDITIONAL_MODULE_KEYS at `ModuleBuilderControllerModule.java:53-67` —
  Vault/Network/Clients are Phase-2, built only when
  `MAIN_MODULE_CORE_AUTO_START=true` (gate confirmed at SDK
  `L1AppStarter.java:69-72`); Execution/FileLogging/Main/Performance/
  PerfTuning/RootProtection are BASIC (always built). Per-file comments match.
- **No real-looking secrets**: `MONGO_DB_AUTH_*` and `ADDITIONAL_VAULT_SECRET_*`
  use `not-set`; all other values are `<placeholder>` or documented defaults.
- Spot-checked defaults: FILE_LOGGING_INFO_OUT_PUT=false matches builder
  default (FileLoggingModuleBuilder.java:115); execution defaults
  (processors/8/4/-1/1024/5000) match ExecutionModuleBuilder.java:99-113.

### 3. Cross-check vs expl/environment/ (expl-02, parallel step) — CONSISTENT

Var families correspond: expl `minimal-mongo`/`mongo-auth` cover the same
MONGO_DB_*/collections/MAIN_MODULE_* names docker splits into
`mongodb`/`collections`/`main`; `vault-secrets` ↔ `secrets`+`vault`;
`file-logging` ↔ `file-logging`; `execution-module` ↔ `execution`;
`infra-plane-performance` ↔ `infra-plane`+`perf`. No name drift. expl scenario
files additionally cover DEBUGGING_MODULE_*/ROOT_PROTECTION_*/SSL — docker
README explicitly documents those families live in core's
`docker/java-21/core-env/` examples and can be added as env_file overrides;
the spec's fixed 9-file list is honored.

### 4. docker/README.md — ACCURATE

- Template-vs-`docker-images`-repo boundary kept and correct.
- Usage (`cp .env.example .env`, copy `infra-plane-env/*.env.example` → `*.env`,
  `docker compose up -d`) is correct for the layout.
- Env-group table's gating notes match code (verified above); pointer to
  `docs/2.0.0/arguments/` trees and core `docker/java-21/core-env/` verified
  to exist.

### 5. Structural parity vs core `docker/java-21` — APPROPRIATE ADAPTATION

Same skeleton (name/services/env_file/volumes/ports/user/tty/entrypoint).
Differences are correct for app-vs-library: JRE image (fat jar, no compile),
jar entrypoint with default `JAR_NAME`, dropped TLS/shared-data mounts
(not needed; keystores reachable via data mount or extra mounts),
`required: false` env_file + `:-` defaults so bare `config` passes.

### 6. Scope — CLEAN

`git status`: step touched only `docker/README.md` (M) + `docker/java-21/`
(??). No `src/` changes attributable to this step; no commits; `plan/`
untracked as required.

## Findings

Blocking: **none**.

Non-blocking observations:

1. README usage does not explicitly say the built fat jar must be placed in
   `${APP_ROOT_PATH}/app` (the `/app/data` mount) — entrypoint expects it
   there. A one-line note would help first-time users; cosmetic for a template.
2. `docker compose --env-file .env.example config` fails on `<...>`
   placeholders — same fill-in convention as core's template; documented.
3. `SERVER_PORT` (app) vs `CONTAINER_PORT` (docker mapping) are two knobs for
   the same effective port; README table explains both — inherent template
   semantics, same as core.
4. DEBUGGING_MODULE_*/ROOT_PROTECTION_*/SSL/clients families are absent from
   `infra-plane-env/` — intentional per spec's fixed 9-file list and
   documented in README; expl/environment covers them at scenario level.

## Re-review requirement

None — verdict is final for round 1.
