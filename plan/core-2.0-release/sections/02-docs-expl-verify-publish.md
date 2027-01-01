# Section 02 — Docs, expl, docker, verification, publication

Scope: everything after the code migration — the `docs/2.0.0/` tree, `expl/` and `docker/` assets, the
verification strategy, and the publication plan for initiative `core-2.0-release` in
`/home/main/Projects/Repositories/own/apps/infra-plane`.

Evidence base: `plan/core-2.0-release/research/{core-2.0-delta,infra-plane-state-and-parity,
ecosystem-core-2.0}.md`; direct inspection of `infra-plane/pom.xml`, `.github/workflows/ci.yml`,
`infra-plane/src/main/java/**` (controllers, loaders, configs), `sdks/core/docs/2.0.0/**`,
`sdks/core/expl/**`, `sdks/core/docker/java-21/**`, `sdks/core/core/pom.xml`.

---

## A. Docs plan — `docs/2.0.0/` for infra-plane

### A.1 Version directory decision

**Decision: `docs/2.0.0/`.** infra-plane's pom (`infra-plane/pom.xml:17`) is currently
`1.5.1-beta-01-SNAPSHOT`. The initiative migrates it to core `2.0.0-beta-01-SNAPSHOT` and the confirmed
intake framing is release parity with core/SDK, which both publish `2.0.0-beta-01-SNAPSHOT`.
Recommendation: bump infra-plane's own version to `2.0.0-beta-01-SNAPSHOT` in the same release step
(that is a pom/version-source change owned by another section; this section's docs assume it) and name
the docs tree `docs/2.0.0/`, mirroring `sdks/core/docs/2.0.0/` exactly. The existing
`docs/1.5.1/arguments/` content (3 `INFRA_PLANE_*` pages + index) is **moved and expanded**, not
deleted — its per-var page format is already correct and should be kept verbatim where the variable
survives.

If the version-bump decision lands differently (e.g. `1.6.0`), rename the directory accordingly before
publication; every docs step below writes under `docs/2.0.0/` as the working assumption.

`docs/README.md` (currently a 4-line stub) becomes a real index pointing at `docs/2.0.0/README.md`,
matching how core keeps a single versioned tree.

### A.2 Target tree

infra-plane is a **deployable Spring Boot + MongoDB service**, not a library, so the tree mirrors
core's *shape* but the content is service-domain. Proposed tree:

```text
docs/
├── README.md                          # index -> docs/2.0.0/
└── 2.0.0/
    ├── README.md                      # doc map, "what this service is / is not" (adapt core's)
    ├── getting-started.md             # FRESH: env setup, MongoDB, vault, first boot, first curl
    ├── migration.md                   # FRESH: infra-plane 1.5.1 -> 2.0.0 operator migration
    ├── known-issues.md                # FRESH
    ├── platform-support.md            # FRESH (Linux-first like core; terminal caveats)
    ├── architecture/
    │   ├── README.md                  # layers L0 core -> L1? -> L2 infra-plane, Spring wiring
    │   └── request-lifecycle.md       # controller -> service -> repository -> Mongo/RAM cache
    ├── arguments/
    │   ├── README.md                  # env-var index (rewrite of docs/1.5.1/arguments/README.md)
    │   ├── mongodb/                   # 9 vars, one file each (core per-var format)
    │   ├── collections/               # 5 vars: DB name + 4 collection names
    │   ├── secrets/                   # MONGO_DB_AUTH_* (3), ADDITIONAL_VAULT_* (2)
    │   ├── infra-plane/               # 3 INFRA_PLANE_* perf vars (move existing pages)
    │   └── core/                      # pointer pages ONLY for core-owned vars infra-plane
    │                                 # deployments must set (FILE_LOGGING_*, VAULT_*, KEY_STORE_*,
    │                                 # TRUST_STORE_*, SSL_*, MAIN_MODULE_APP_PORT, ...) — link to
    │                                 # core docs, do not duplicate
    ├── components/
    │   ├── README.md                  # index of infra-plane classes
    │   ├── controllers.md             # Base/Services/Configs/Tokens/ServiceReports/Universal
    │   ├── services.md                # Base_Service + domain services
    │   ├── repositories.md            # *RepositoryImpl + Saved* RAM-cache layer
    │   ├── models.md                  # Service/Config/Token/ServiceReport models, Sensitive fields
    │   ├── security.md                # SecurityController, token permission model
    │   └── commands.md                # L1 command tree: saved-entities list/purge/reload etc.
    ├── usage/
    │   ├── README.md
    │   ├── rest-api.md                # FULL endpoint reference (see A.3)
    │   ├── terminal.md                # interactive commands incl. saved-entities ops
    │   ├── configuration.md           # how env groups load, all-or-nothing perf group, secrets flow
    │   └── operations.md              # reload/purge semantics, RAM vs MongoDB truth source
    ├── integration/
    │   ├── README.md
    │   ├── sdk-consumers.md           # infra-plane-integration-sdk wire contract
    │   ├── endpoints.md               # endpoint catalog as consumed by SDK 1.5.1/2.0.0
    │   └── wire-compatibility.md      # what must never change (paths, JSON shapes, auth headers)
    ├── conventions/
    │   └── README.md                  # infra-plane conventions: ProcessingResult, module keys,
    │                                 # static-field configs vs *Module POJOs (post-rename state)
    └── terminal/  (optional, 1 page)  # or fold into usage/terminal.md — decide by volume
```

Do **not** copy core's `execution/`, `performance/`, `network/`, `logging/` trees wholesale — those
describe core internals. Instead: infra-plane `usage/configuration.md` covers file-logging env vars
by reference to core docs; a short `usage/logging.md` is acceptable if operators need the session-tree
story (see migration.md below).

### A.3 Page-by-page: adapt vs write fresh

| Core page | Disposition for infra-plane |
|---|---|
| `docs/2.0.0/README.md` | **Adapt** core's structure; rewrite "what this is" for a Spring Boot service; keep Documentation map table |
| `getting-started.md` | **Fresh.** Prereqs (Java 21, Maven 3.8+, MongoDB), env var walkthrough using `expl/environment/*.env.example`, `mvn -B -ntp -f infra-plane/pom.xml clean install`, run jar, `curl /infra-plane/status`, terminal smoke (`$ help`) |
| `migration.md` | **Fresh** (operator-facing, not core's consumer checklist). Contents: (1) version/coordinates, (2) renamed core env vars table copied from core `docs/2.0.0/migration.md` §6 (`APP_NAME`→`MAIN_MODULE_APP_NAME`, etc. — deployments must rename), (3) file-logging session-tree layout change + log-shipping impact, (4) `$ rb-config`→`$ rb-modules`, `$ log-sessions`/`$ log-audit`/`$ exe-*` new commands, (5) REST endpoint/payload stability guarantee, (6) secrets handling (`KEY_STORE_PWD`/`TRUST_STORE_PWD` cleared after boot) |
| `arguments/` per-var pages | **Adapt format, fresh content.** Use core's exact page skeleton (Name/Type/Category/Required when/Default/Purpose/Example/Used by/Stored in/Related variables — see `core/docs/2.0.0/arguments/main/MAIN_MODULE_APP_NAME.md`). One file per var in the groups below |
| `usage/terminal.md` | **Adapt** core's terminal page + infra-plane command list from `L1CommandSetter` |
| `usage/configuration.md` | **Adapt** core's configuration page shape; content = env-group loading order (`MongoDBConfigurations_EnvLoader` → secrets env loader → `AdditionalVautlSecrets_EnvLoader` → remote `AdditionalSecrets_Loader` → perf builder), all-or-nothing semantics |
| `components/*` | **Fresh** — infra-plane classes only (core component docs do not apply) |
| `integration/*` | **Fresh** — SDK wire contract is infra-plane-specific |
| `known-issues.md`, `platform-support.md` | **Fresh**, short |
| `conventions/README.md` | **Adapt** core conventions page for service-side naming (`*Module`, `Lx...Int`, kebab-case keys) as adopted by the migration |

### A.4 Complete env-var inventory for `arguments/`

Verified by grep over `infra-plane/src/main/java` (`environment.parse*` calls, `SecretManager` keys,
`EndPointConfigurations`-adjacent config). **All app-owned var names are unaffected by the core
rename** — they are parsed via `LxEnvironmentInt.parseX` and keep their names.

**`mongodb/` group — `MongoDBConfigurations_EnvLoader.java:40-62` (9 vars, all-or-nothing when
`MONGO_DB_USE=true`; when `false` the rest are cleared and loading is skipped):**

| Var | Type | Notes |
|---|---|---|
| `MONGO_DB_USE` | boolean, required | master switch; `false` skips all dependent vars |
| `MONGO_DB_HOST` | string, required if use | |
| `MONGO_DB_PORT` | port/int, required if use | parsed via `parsePort` |
| `MONGO_DB_AUTH` | boolean, required if use | enables auth + secret requirements |
| `INFRASTRUCTURE_DATA_BASE_NAME` | string, required if use | DB name |
| `SERVICES_COLLECTION_NAME` | string, required if use | |
| `CONFIGS_COLLECTION_NAME` | string, required if use | |
| `SERVICES_REPORTS_COLLECTION_NAME` | string, required if use | |
| `TOKENS_COLLECTION_NAME` | string, required if use | |

**`secrets/` group:**

| Var | Type | Notes |
|---|---|---|
| `MONGO_DB_AUTH_DATA_BASE` | char[] secret | env OR vault; consumed by `MongoDBSecrets_EnvLoader`/`AdditionalSecrets_Loader`, cleared from `SecretManager` after Spring start (`Main.java:89`) |
| `MONGO_DB_AUTH_USER` | char[] secret | same |
| `MONGO_DB_AUTH_PWD` | char[] secret | same |
| `ADDITIONAL_VAULT_SECRET_PATH` | char[] secret | only loaded when `VAULT_USE` and `MONGO_DB_AUTH` are true (`AdditionalVautlSecrets_EnvLoader.java:44-49`); used to fetch secrets from Vault (`AdditionalSecrets_Loader.java:99-123`) |
| `ADDITIONAL_VAULT_SECRET_TOKEN` | char[] secret | same |
| `KEY_STORE_PWD`, `TRUST_STORE_PWD` | char[] secret | **core-owned** (`NetworkModule`/SSL); read by `MongoDBSetter.java:106,121` for Mongo TLS — document in `core/` pointer group, note infra-plane consumption |

**`infra-plane/` group — `InfraPlanePerformanceConfigurationsBuilder.java:39-43` (3 vars,
all-or-nothing with default fallback, non-fatal):** the existing 3 pages move unchanged
(`INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` default 600000, `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE`
default 10000 `-1`=unlimited, `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` default 1000 `>=1`).

**`core/` pointer group:** one `README.md` + short pointer pages (or a single table page — prefer a
table to keep file count sane) listing core-owned vars an infra-plane deployment typically sets:
`MAIN_MODULE_APP_NAME`, `MAIN_MODULE_APP_PORT` (default 8080), `MAIN_MODULE_CORE_AUTO_START`,
`MAIN_MODULE_IS_APP_ACTIVE`, `FILE_LOGGING_*` family, `VAULT_*` family, `KEY_STORE_*`/`TRUST_STORE_*`/
`SSL_*`/`TLS_VERSION`/`SSL_CONTEXT_NAME`, `NETWORK_*`/`HTTP_REQUESTS_TIME_OUT_MS`, `*_HTTP_CLIENT_*`,
`DEBUGGING_MODULE_*`, `PERFORMANCE_MODULE_*`, `EXECUTION_MODULE_*`, `PERF_*`. Each row links to the
corresponding `core/docs/2.0.0/arguments/...` page (same relative names post-rename). Do **not**
duplicate core var semantics.

### A.5 REST API reference content (`usage/rest-api.md`)

Source of truth: `controllers/*.java` + `additional_modules/configs/EndPointConfigurations.java`.
Root prefix `/infra-plane` (`ROOT_END_POINT`, line 9) + `GET /status` (`Base_Controller.java:20`).
Document every mapping with method, path, auth requirement (via `SecurityController` token
permissions), request/response model (`Service_Model`, `Config_Model`, `Token_Model`,
`ServiceReport_Model` — verify exact model class names during implementation), and RAM-cache
semantics (`Saved*` entities). Groups:

- `/services` — exist-by-id, fetch-by-id, place, replace-by-id, remove-by-id (5 endpoints)
- `/configs` — exist/fetch/fetch-owned-by-id/fetch-owned-list/place/replace/remove (7)
- `/tokens` — exist/fetch/place/replace/remove/approve-access-to-end-point (6)
- `/service-reports` — exist/fetch/fetch-owned-by-id/fetch-owned-list/place/replace/
  replace-content-by-id/remove (8)
- `/universal` — exist/fetch(+many)/place(+many)/replace(+many)/remove(+many) — all POST/PUT/DELETE
  per `Universal_Controller.java` (note comment "TEMPORALLY NO SECURE LAYERS" at line 23 — document
  actual auth behavior, flag in known-issues if unsecured)

`integration/endpoints.md` + `wire-compatibility.md` must state explicitly: these paths and JSON
shapes are the contract consumed by `infra-plane-integration-sdk`; SDK 1.5.1 clients must keep
working (ecosystem-core-2.0.md Q3/Q6).

---

## B. `expl/` plan

Mirror core's `expl/` layout (`sdks/core/expl/`: README operator guide + `consumer-maven/`,
`environment/`, `docker/`, `downstream/`, `vault/`), adapted to a deployable service. infra-plane
`expl/README.md` is currently 5 lines — rewrite to core's guide shape (safety/secret-hygiene section,
canonical layout, per-artifact instructions, intentionally-absent categories).

Proposed tree:

```text
expl/
├── README.md                              # operator guide (adapt core's sections)
├── environment/
│   ├── infra-plane-mongodb.env.example    # MONGO_DB_USE/HOST/PORT + db/collection names (no auth)
│   ├── infra-plane-mongodb-auth.env.example  # + MONGO_DB_AUTH=true + MONGO_DB_AUTH_* placeholders
│   ├── infra-plane-vault-secrets.env.example # ADDITIONAL_VAULT_SECRET_PATH/TOKEN placeholders
│   ├── infra-plane-performance.env.example   # EXISTS — keep, link from README
│   └── infra-plane-core.env.example       # core-owned vars an operator must set
│                                          # (MAIN_MODULE_APP_PORT, FILE_LOGGING_*, VAULT_*, SSL_*)
├── docker/
│   └── java-21-template-expectations.md   # what docker/java-21/ provides for THIS service
├── vault/
│   ├── mongo-db-auth-secret.example.json  # shape of the vault doc fetched via
│   │                                      # ADDITIONAL_VAULT_SECRET_PATH (MONGO_DB_AUTH_* keys)
│   └── vault-expectations.md
└── downstream/                            # OPTIONAL — only if cheap: curl examples per endpoint
    └── rest-smoke.md                      # curl commands for /status and one CRUD round-trip
```

Decisions:
- **No `consumer-maven/`** — infra-plane is not a library; a Maven consumer example makes no sense.
  Replace with `downstream/rest-smoke.md` (curl) — cheaper and more honest.
- All env examples are `.example` templates with `REPLACE_ME`/placeholder values; README repeats
  core's secret-hygiene rules verbatim-adapted.
- "Artifact categories intentionally not present": remote-config/remote-report (infra-plane *stores*
  configs/reports but does not define a remote-config fetch contract — verify and state precisely),
  SDK client example (SDK repo owns that).

---

## C. `docker/` plan

Current: `docker/README.md` stub deferring to the `docker-images` repo. Core's `docker/java-21/` is a
**consumer-app template** (compose + `core-env/*.env.example` + `add-env/*.env.example` +
`.env.example`), not image builds — images live in `docker-images`.

**Decision: give infra-plane its own `docker/java-21/` adapted from core's**, because infra-plane is
the deployable artifact and operators need a working compose/env skeleton. Keep the stub README's
pointer to `docker-images` for actual image builds.

```text
docker/
├── README.md                     # keep + extend: pointer to docker-images for images,
│                                 # link to docker/java-21/ templates
└── java-21/
    ├── docker-compose.yml        # adapted: single java-app service running the infra-plane jar
    ├── .env.example              # container/dir/net vars (adapt core's)
    ├── infra-plane-env/
    │   ├── mongodb.env.example       # from expl/environment infra-plane-mongodb*.env.example
    │   ├── mongodb-auth.env.example  # optional, commented in env_file list
    │   ├── vault-secrets.env.example # optional
    │   ├── performance.env.example   # INFRA_PLANE_* group
    │   └── core.env.example          # FILE_LOGGING_*, MAIN_MODULE_APP_PORT, VAULT_*, SSL_*...
    └── add-env/                   # optional operator extras (shared.env placeholder only)
```

Compose specifics vs core's template:
- `entrypoint`: `java ${JAVA_OPTS} -jar ${APP_DATA_PATH}/${JAR_NAME}` where `JAR_NAME` is the
  Spring Boot fat jar `infra-plane-<version>.jar` produced by `spring-boot-maven-plugin`
  (`infra-plane/pom.xml:69-72`) — core's template already does exactly this; only env_file names and
  docs change.
- env_file list: `infra-plane-env/mongodb.env` + `core.env` required; auth/vault/performance optional
  (commented, matching core's `add-env` optional pattern).
- Volumes: `FILE_LOGGING_BASE_DIRECTORY` target + optional shared-data mount; ports: Spring Boot
  port (`MAIN_MODULE_APP_PORT`/`APP_PORT`, default 8080) — document that the app port env var is
  `MAIN_MODULE_APP_PORT` in 2.0.0.
- Optional `mongo` service in compose: **decide** — a compose-managed MongoDB is convenient for smoke
  tests but adds maintenance; recommend documenting external MongoDB and adding a commented-out
  `mongo` service block only if the implementer judges it cheap. Flag as open question OQ-1.

---

## D. Verification strategy

### D.1 Canonical commands (from `.github/workflows/ci.yml` + core `RELEASING.md`)

```bash
# whitespace gate (same as CI)
git diff --check

# canonical build+test (CI line 50; run from repo root)
mvn -B -ntp -f ./infra-plane/pom.xml clean verify

# release-shape check (unsigned; mirrors core RELEASING.md local validation)
mvn -B -ntp -f ./infra-plane/pom.xml -Prelease -Dgpg.skip=true clean verify
# expected artifacts: infra-plane-<ver>.jar (+ -sources.jar/-javadoc.jar under -Prelease once the
# release profile is ported — depends on section owning pom changes)
```

Coverage report lands at `infra-plane/target/site/jacoco/index.html` **only after** the jacoco
plugin is added to `infra-plane/pom.xml` (port from `sdks/core/core/pom.xml:167-185`, jacoco
0.8.16, `prepare-agent` + `report` at `test` phase). Core enforces **no coverage thresholds** —
verify no `check` goal/rule is added unless a threshold step is explicitly planned; recommend
matching core exactly (report only, CI uploads artifact).

### D.2 Test strategy

Current state: 5 test files, ~612 lines, all pure unit tests (no Spring context, no MongoDB):
`TestInfrastructureSmokeTest`, `tools/BatchingSupportTest`,
`tools/saved_entities/SavedEntitiesBoundsTest`,
`additional_modules/configs/InfraPlanePerformanceConfigurationsTest`,
`.../builders/env/InfraPlanePerformanceConfigurationsBuilderTest`.

Reasonable scope for this initiative (do NOT attempt Spring/Mongo integration tests — no test
infrastructure exists and MongoDBTest would need embedded/fongo deps not in the ecosystem):

1. Keep all 5 existing tests green after the core-2.0 rewrite (they import `ModuleManager`,
   `Environment`, `ProcessingResult` — imports must be updated to `core.core.ModuleManager`,
   `tools.EnvironmentModule`/`LxEnvironmentInt`).
2. Add unit tests for the highest-value pure paths, using `EnvironmentModule.of(Map)` to inject env
   (pattern already used by `InfraPlanePerformanceConfigurationsBuilderTest`):
   - `MongoDBConfigurations_EnvLoader` — all-or-nothing group, `MONGO_DB_USE=false` skip path,
     missing-var failure. (Rename target depends on section-01 configs→modules decision.)
   - `MongoDBSecrets_EnvLoader` — secret-store population via `LxSecretStoreInt`.
   - `AuthHashSupport` — `Parse.toSha256` hash check paths (2 `Parse.to` call sites).
   - `AdditionalVautlSecrets_EnvLoader` gating logic (skipped when vault/mongo-auth disabled).
   These are fresh-context-friendly, one test class per loader.
3. `TestInfrastructureSmokeTest` — verify it still exercises bootstrap post-migration; extend only
   if it currently asserts removed APIs.

### D.3 Smoke checks

- **Unit/bootstrap smoke**: `TestInfrastructureSmokeTest` via `mvn ... test` (or `verify`).
- **Manual boot smoke** (documented in getting-started.md, not CI): run the jar with
  `MONGO_DB_USE=false` + minimal `MAIN_MODULE_*`/`FILE_LOGGING_*` env → expect `<=== L2 ... ===>`
  logs and terminal prompt; `curl http://localhost:<port>/infra-plane/status`. **Open question
  OQ-2:** whether the app fully boots with `MONGO_DB_USE=false` (services may still require Mongo) —
  the docs step must verify this empirically and document the minimal env set; if it doesn't boot,
  document the required MongoDB and mark manual smoke as "requires MongoDB".
- **REST smoke**: `curl /infra-plane/status` + one `/services` CRUD round-trip — documented in
  `expl/downstream/rest-smoke.md`; manual, not automated (no Spring test infra).
- **Normalized-diff verification**: not applicable — no golden-file/normalized-output mechanism
  exists in infra-plane; core's `git diff --check` whitespace gate is the only diff check. Skip.

### D.4 Per-step acceptance commands

Every implementation/docs step accepts on: `mvn -B -ntp -f ./infra-plane/pom.xml clean verify`
green + `git diff --check` clean. Docs/expl steps additionally accept on file-existence +
cross-link checks (all relative links resolve; every env var named in docs exists in the loader
source — grep-verifiable).

---

## E. Publication plan

- **Work type**: `impr`. **Branch**: `dev` (repo convention; `main` untouched).
- **No push, no PR** — commits are local only; publication (push/PR/merge to `main`) requires an
  explicit user request per global git rule and the dev-first public-repo rule (green CI on `dev`
  before any `main` promotion — CI currently only watches `main`, see below).
- **CI fix required first** (owned by config section, prerequisite for any future push):
  `.github/workflows/ci.yml` lines 4-8 must add `dev` to push/pull_request branches, matching core.
- **Commit split** — SUPERSEDED by PLAN.md §12 (authoritative). Summary: local commits on `dev`,
  each compiling, in order: (1) root/community files + pom machinery + version resource (green on
  core 1.5.1) (rb-02+rb-03+rb-04); (2) core 2.0.0-beta-01 API migration (rb-05+rb-06+rb-07);
  (3) convention refactor (rb-08+rb-09a+rb-09b+rb-10); (4) tests (verify-01); (5) docs
  (rb-11+doc-*); (6) expl/docker (expl-01+docker-01). This section's earlier prefixed-commit
  draft (`impr:`/`test:`/`docs:`/`chore:`) is REJECTED — use plain capitalized sentences ending
  with a period, no type prefixes (matches core history + DP-3510 style).
- **Final report contents**: commit list with hashes, `mvn clean verify` + `-Prelease` output
  summary, jacoco report path, docs tree listing, open questions resolved/deferred, explicit
  statement that nothing was pushed.

---

## F. Step decomposition

External prerequisites (owned by other sections, referenced not duplicated): core-2.0 API migration
must be merged into the working tree before docs `components/`/`arguments/` pages can name final
class/module names; pom version bump to `2.0.0-beta-01-SNAPSHOT` before docs README/migration can
state the version; configs→modules rename decision affects class names in `components/` docs.
Steps below encode this via `depends_on` where the dependency is within this section and via
`inputs` notes where it crosses sections (use the placeholder `core-2.0-migration` — the
orchestrator maps it to the real step id from section 01).

### Step doc-01 — docs/2.0.0 skeleton + top-level pages
- id: doc-01
- stage: docs
- title: Create docs/2.0.0 tree skeleton, README, getting-started, migration, known-issues, platform-support
- goal: Establish `docs/2.0.0/` with the 6 top-level files; fold/move `docs/1.5.1/arguments/` perf pages into `docs/2.0.0/arguments/infra-plane/`; update `docs/README.md` index; remove emptied `docs/1.5.1/`.
- depends_on: [rb-07]
- touches: [docs/README.md, docs/2.0.0/{README.md,getting-started.md,migration.md,known-issues.md,platform-support.md}, docs/2.0.0/arguments/infra-plane/, docs/1.5.1/]
- inputs: [research/core-2.0-delta.md §1.8/§5, research/infra-plane-state-and-parity.md §6, core/docs/2.0.0/{README.md,getting-started.md,migration.md,known-issues.md,platform-support.md} as format references, expl/environment/*.env.example]
- outputs: [docs/2.0.0/ skeleton with 6 top-level docs, moved INFRA_PLANE_* argument pages, updated docs/README.md]
- acceptance:
  - `test -f docs/2.0.0/getting-started.md && test -f docs/2.0.0/migration.md`
  - migration.md contains the renamed core env-var table (spot-check `MAIN_MODULE_APP_NAME`, `DEBUGGING_MODULE_INFO_OUT_PUT`)
  - `docs/1.5.1/` no longer contains the moved files; `docs/README.md` links `docs/2.0.0/README.md`
  - all relative links in new files resolve (`grep -o ']([^)]*)' | check`)
- size: one doc group (top-level pages)

### Step doc-02 — arguments reference: mongodb + collections groups
- id: doc-02
- stage: docs
- title: Write arguments/ pages for MONGO_DB_* and collection-name env vars
- goal: One core-format page per var for the 9 env-loader vars (post-rename loader/module names from rb-09a) + 5 db/collection vars; rewrite `arguments/README.md` index covering all groups.
- depends_on: [doc-01, rb-10]
- touches: [docs/2.0.0/arguments/{README.md,mongodb/,collections/}]
- inputs: [infra-plane/.../loaders/env/MongoDBConfigurations_EnvLoader.java:40-62,94-139, core/docs/2.0.0/arguments/main/MAIN_MODULE_APP_NAME.md format, expl/environment/infra-plane-mongodb*.env.example (from expl-01 if landed, else inline values)]
- outputs: [14 argument pages + index]
- acceptance:
  - every var in `MongoDBConfigurations_EnvLoader` has exactly one page; index table lists all groups
  - page skeleton matches core format (Name/Type/Category/Required when/Default/Purpose/Example/Used by/Stored in/Related variables)
- size: one arguments group pair

### Step doc-03 — arguments reference: secrets + core-pointer groups
- id: doc-03
- stage: docs
- title: Write arguments/ pages for secrets vars and core-owned pointer group
- goal: Pages for `MONGO_DB_AUTH_DATA_BASE/USER/PWD`, `ADDITIONAL_VAULT_SECRET_PATH/TOKEN`; `arguments/core/README.md` pointer table linking core-owned vars (FILE_LOGGING_*, VAULT_*, KEY_STORE_*/TRUST_STORE_*/SSL_*, MAIN_MODULE_*, DEBUGGING_MODULE_*, PERFORMANCE_MODULE_*, EXECUTION_MODULE_*, PERF_*) to core docs.
- depends_on: [doc-01, rb-10]
- touches: [docs/2.0.0/arguments/{secrets/,core/,infra-plane/README.md update if needed}]
- inputs: [loaders/env/MongoDBSecrets_EnvLoader.java, loaders/env/AdditionalVautlSecrets_EnvLoader.java, loaders/remote/AdditionalSecrets_Loader.java, setters/MongoDBSetter.java:106-121, Main.java:87-95, core/docs/2.0.0/arguments/ tree]
- outputs: [5 secrets pages + core pointer page + index update]
- acceptance:
  - secret pages state env-or-vault dual source and post-boot `SecretManager` clearing
  - pointer page links resolve to `../../../../../sdks/core`-style relative paths OR absolute repo-relative notes — **decision: use plain URLs/paths to core docs repo paths, not fragile relative links** (open question OQ-3)
- size: one arguments group pair

### Step doc-04a — usage/rest-api.md (full REST endpoint reference)
- id: doc-04a
- stage: docs
- title: Write usage/rest-api.md documenting every controller mapping
- goal: Complete REST API reference — every mapping in `EndPointConfigurations` + `Base_Controller /status` with method+path+request/response shape; document `Universal_Controller` actual auth behavior and the "TEMPORARILY NO SECURE LAYERS" posture honestly.
- depends_on: [doc-01, rb-10]  (rb-10 = post-rename class names; `core-2.0-migration`=rb-07 already implied)
- touches: [docs/2.0.0/usage/rest-api.md, docs/2.0.0/usage/README.md]
- inputs: [controllers/*.java mappings, EndPointModule/EndPointConfigurations post-rename name, SecurityController.java, research/ecosystem-core-2.0.md Q3/Q6 wire contract]
- outputs: [rest-api.md + usage index]
- acceptance:
  - rest-api.md lists every mapping in the endpoint-constants class + `Base_Controller /status` with method+path
  - security posture section states what is actually enforced vs open
  - wire-compat note names the SDK artifact and path/JSON stability requirement
- size: one page (dense reference)

### Step doc-04b — usage/terminal/configuration/operations + integration + conventions + architecture pages
- id: doc-04b
- stage: docs
- title: Write remaining usage/, integration/, conventions/, architecture/ pages
- goal: `usage/{README,terminal,configuration,operations}.md` (rest-api.md owned by doc-04a), `integration/{README,sdk-consumers,endpoints,wire-compatibility}.md`, `conventions/README.md`, `architecture/{README,request-lifecycle}.md`.
- depends_on: [doc-01, doc-04a, rb-10]
- touches: [docs/2.0.0/{usage/,integration/,conventions/,architecture/,components/README.md stub}]
- inputs: [L1CommandSetter/CommandSetterModule post-rename command list, services/, repositories/, models/, core/docs/2.0.0/{usage/,integration/,conventions/,architecture/} format refs]
- outputs: [~10 pages]
- acceptance:
  - every registered terminal command appears in usage/terminal.md
  - wire-compatibility.md names the SDK artifact and states path/JSON stability
  - configuration.md documents env loading order (env → vault → remote) with final module names
- size: large — if implementer struggles, split integration/ into its own step (doc-04c)

### Step doc-05 — components reference pages
- id: doc-05
- stage: docs
- title: Write components/ pages for infra-plane classes
- goal: `components/{README,controllers,services,repositories,models,security,commands}.md` documenting infra-plane's own classes post-rename (final names depend on rb-08/rb-09/rb-10 outcomes).
- depends_on: [doc-01, rb-10]
- touches: [docs/2.0.0/components/]
- inputs: [controllers/, services/, repositories/ (Saved* caches), models/, security/SecurityController.java, additional_modules/command/**, post-migration class names]
- outputs: [7 component pages]
- acceptance:
  - every public controller/service/repository class is named in the pages; `grep -rn "Configurations" docs/2.0.0/components/` returns nothing (rename landed in rb-09a — unconditional)
- size: one doc group

### Step expl-01 — expl/ environment examples + README rewrite
- id: expl-01
- stage: expl
- title: Expand expl/ with env examples, vault example, README operator guide, rest-smoke
- goal: Create `expl/environment/` 4 new `.env.example` files (mongodb, mongodb-auth, vault-secrets, core), `expl/vault/{mongo-db-auth-secret.example.json,vault-expectations.md}`, `expl/downstream/rest-smoke.md`, `expl/docker/java-21-template-expectations.md`; rewrite `expl/README.md` to core's guide shape.
- depends_on: [doc-02, doc-03]  (env var set must be final)
- touches: [expl/README.md, expl/environment/, expl/vault/, expl/downstream/, expl/docker/]
- inputs: [docs/2.0.0/arguments/** (final var list), core/expl/README.md + core/expl/environment/*.env.example + core/expl/vault/* format refs, loaders source for secret JSON shape]
- outputs: [~9 expl files]
- acceptance:
  - every var in the arguments index has a corresponding example or is explicitly core-owned
  - no real secrets; README contains secret-hygiene section
  - `rest-smoke.md` curl commands match documented endpoints
- size: one expl tree

### Step docker-01 — docker/java-21 templates
- id: docker-01
- stage: expl
- title: Create docker/java-21 compose + env templates for infra-plane
- goal: `docker/java-21/{docker-compose.yml,.env.example,infra-plane-env/*.env.example,add-env/}` adapted from core's consumer template for the infra-plane Spring Boot jar; update `docker/README.md`.
- depends_on: [expl-01]
- touches: [docker/README.md, docker/java-21/]
- inputs: [core/docker/java-21/** as template, expl/environment/*.env.example, infra-plane/pom.xml spring-boot-maven-plugin]
- outputs: [compose file + ~7 env examples + README update]
- acceptance:
  - compose `env_file` entries all have matching `.env.example` files
  - entrypoint runs `java -jar` the infra-plane fat jar; port var documented as `MAIN_MODULE_APP_PORT`
  - `docker compose -f docker/java-21/docker-compose.yml config` validates (with placeholder envs substituted or `--env-file` on examples — verify syntactically at minimum)
- size: one docker template set

### Step verify-01 — test-infra: new unit tests for loaders and AuthHashSupport
- id: verify-01
- stage: tests
- title: Add unit tests for env loaders and AuthHashSupport; fix existing tests for core 2.0 imports
- goal: New tests ONLY: post-rename env-loader test classes (names per rb-09a outcome), secrets-loader test, `AuthHashSupportTest`. Existing-test import fixes belong to rb-07 (its green gate owns them); this step adds coverage on top.
- depends_on: [rb-10]
- touches: [infra-plane/src/test/java/**]
- inputs: [loader sources, EnvironmentModule.of(Map) pattern from InfraPlanePerformanceConfigurationsBuilderTest, LxSecretStoreInt/SecretManagerModule API]
- outputs: [~4 new test classes]
- acceptance:
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green with new tests counted in surefire output
  - `git diff --check` clean
- size: one test group (loaders+hash)

### Step verify-02 — full verification pass + smoke documentation check
- id: verify-02
- stage: tests
- title: Run canonical verification and record evidence; validate docs cross-references
- goal: Execute `mvn -B -ntp -f ./infra-plane/pom.xml clean verify`, `-Prelease -Dgpg.skip=true clean verify`, `git diff --check`; manual boot smoke (executable spec below, resolves OQ-2); verify every docs relative link and env-var name.
- Boot smoke spec (run from repo root, timeout 120s):
  1. Build env file `/tmp/infra-plane-smoke.env` with minimal vars: `MONGO_DB_USE=false`, `MAIN_MODULE_APP_NAME=infra-plane-smoke`, `MAIN_MODULE_APP_PORT=18080`, `INFRA_PLANE_TERMINAL_DAEMON=true` (if that var survives migration — else omit), plus whatever `docs/2.0.0/getting-started.md` declares minimal.
  2. `timeout 120 mvn -B -ntp -f ./infra-plane/pom.xml spring-boot:run -Dspring-boot.run.arguments="--spring.config.additional-location=optional:file:/tmp/infra-plane-smoke.env"` OR `java -jar infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar` with env sourced — record which was used.
  3. Pass criteria: process stays up ≥30s without exception; `curl -s -o /dev/null -w '%{http_code}' http://localhost:18080/infra-plane/status` (ROOT_END_POINT=`/infra-plane` + `@GetMapping("/status")` on Base_Controller) returns a documented 2xx/401 (per SecurityController); then kill.
  4. Record outcome (boot ok/fail, `MONGO_DB_USE=false` behavior, minimal env set) in STATUS.md verification log and reflect it in getting-started.md if the documented minimal set was wrong.
- depends_on: [doc-01, doc-02, doc-03, doc-04a, doc-04b, doc-05, expl-01, docker-01, verify-01, rb-11] (all section steps)
- touches: [plan/core-2.0-release/STATUS.md verification log, docs/2.0.0/getting-started.md (only if smoke disproves it)]
- inputs: [all prior outputs, .github/workflows/ci.yml, core/RELEASING.md validation commands]
- outputs: [verification evidence appended to STATUS.md]
- acceptance:
  - verify + release-shape builds green; jacoco report exists at `infra-plane/target/site/jacoco/index.html`
  - smoke result recorded with the exact command used and HTTP status observed
- size: one verification pass

### Step pub-01 — local commits on dev grouped by concern + final report
- id: pub-01
- stage: implementation
- title: Create local commits grouped by concern and produce final report
- goal: Commit all initiative changes on `dev` in the ordered split from §E (core migration → refactor → tests → docs → config/expl); NO push, NO PR; write final report (commit hashes, verify output, docs tree, open questions).
- depends_on: [verify-02]
- touches: [git index/working tree on dev]
- inputs: [§E publication plan (superseded — PLAN.md §12 is authoritative), STATUS.md, all section outputs]
- outputs: [local commits on dev, final report text for orchestrator]
- acceptance:
  - `git log --oneline dev` shows grouped commits with DP-3510 message style; `git status` clean except gitignored `plan/`
  - nothing pushed: `git status -sb` shows no ahead-of-origin without explicit user request — actually commits WILL be ahead of origin locally; assert `git log origin/dev..dev` lists exactly the planned commits and no push was performed
- size: one publication step

---

## Open questions

- **OQ-1**: compose-managed MongoDB service in `docker/java-21/docker-compose.yml` — include as
  commented optional block or omit? (Recommend: omit, document external MongoDB.)
- **OQ-2**: does infra-plane boot with `MONGO_DB_USE=false`? Determines minimal-env smoke docs.
  Verify empirically in verify-02; document outcome either way.
- **OQ-3**: RESOLVED (PLAN.md §13) — `arguments/core/` pointer pages use plain
  `core/docs/2.0.0/arguments/...` repo-path notation + note that core is a sibling public repo.
- **OQ-4**: does the configs→modules rename (section-01 decision) rename infra-plane's own
  `MongoDBConfgurations`/`EndPointConfigurations`/`InfraPlanePerformanceConfigurations`? If yes,
  components/arguments docs must use final names — doc-05 depends on that outcome.
- **OQ-5**: infra-plane version — this section assumes `2.0.0-beta-01-SNAPSHOT` + `docs/2.0.0/`.
  Confirm with orchestrator; if version stays `1.5.1`, rename dir before publication.
- **OQ-6**: `Universal_Controller` comment "TEMPORARILY NO SECURE LAYERS" — document actual auth
  behavior in rest-api.md/known-issues.md; if genuinely unsecured, flag to orchestrator as a
  security finding, not a docs decision.
