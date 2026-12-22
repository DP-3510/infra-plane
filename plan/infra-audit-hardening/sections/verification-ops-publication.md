# Section — Verification, ops surface, remediation steps, contracts, publication

**Initiative:** `infra-audit-hardening` · **Repo:** `DP-3510/infra-plane` (public, Apache-2.0) · **Branch:** `main-dev` (local commits only, no push/PR without explicit user request).
**Inputs:** `research/api-security-audit.md`, `research/concurrency-audit.md`, `research/performance-audit.md`, `research/surface-drift-audit.md`; verified against `infra-plane/pom.xml`, `.github/workflows/ci.yml`, `tools/docs/`, `CONTRIBUTING.md`, `docker/`, `docs/`, and command-setter sources on `main-dev` @ `0709fa8`.

---

## 1. Verification strategy — real commands

All commands discovered from repo sources (no generic assumptions). Single Maven module: `infra-plane/pom.xml` (no root aggregator pom; same shape as QRE). Java `[21,22)` enforced by enforcer (`pom.xml:151-156`); `-Xlint:all -Werror` on main **and** test compile (`pom.xml:177-203`).

### Prerequisite — core SNAPSHOT

`io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT` is unpublished; local builds need it installed first (CI does exactly this, `ci.yml:55-66`):

```bash
mvn -B -ntp -f /home/main/Projects/Repositories/own/sdks/core/core/pom.xml clean install -DskipTests
```

(Verified path: `/home/main/Projects/Repositories/own/sdks/core/core/pom.xml` exists; repo root has no pom.)

### Command table

| Purpose | Exact command | Cost | When to run |
|---|---|---|---|
| Compile only (cheap wave-gate) | `mvn -B -ntp -f infra-plane/pom.xml -DskipTests compile` | ~seconds after warm repo | Every wave touching `src/main` |
| Compile + test-compile (cheap wave-gate) | `mvn -B -ntp -f infra-plane/pom.xml -DskipTests test-compile` | ~seconds | Every wave touching `src/test` |
| Single test class (cheap wave-gate) | `mvn -B -ntp -f infra-plane/pom.xml test -Dtest=SecurityControllerTest` | seconds–tens of seconds | Per-step targeted verification |
| Unit tests only | `mvn -B -ntp -f infra-plane/pom.xml test` | ~1–3 min (54 test files) | After each implementation wave |
| Full verify (CI-equivalent) | `mvn -B -ntp -f infra-plane/pom.xml clean verify` | minutes; runs surefire 3.7.0 + JaCoCo `prepare-agent`/`report` bound to `test` phase (`pom.xml:206-233`) | End of each stage / before any commit series |
| jcstress (opt-in, NOT in default lifecycle) | `mvn -B -ntp -f infra-plane/pom.xml -Pjcstress verify` — smoke variant `-Djcstress.iters=1 -Djcstress.time=50` (`pom.xml:247-316`) | minutes–tens of minutes | Concurrency-fix steps that touch `Saved*` caches, `MongoDBModule`, `InfraPlanePerformanceModule`, executor; verdicts reported, never gated |
| jcstress result artifact | `infra-plane/target/jcstress-results/*.bin` + console verdict table | — | Archive path in STATUS evidence log |
| Docs gate (full, CI-required) | `npm ci --prefix tools/docs` (once; `node_modules` already in-tree) then `bash tools/docs/check-docs.sh` | ~1–2 min with cached Chrome; mermaid stage heaviest | Any `*.md` change — mandatory before commit |
| Docs gate (cheap partial) | `python3 tools/docs/check-links.py $(tools/docs/list-md-files.sh)` and `python3 tools/docs/check-freshness.py …` | seconds | Fast pre-check during docs edits |
| Docker compose validation | `cd docker/java-21 && docker compose config --quiet` | seconds | Any `docker/**` change; exit 0 expected (`env_file` entries are `required: false`, `docker-compose.yml:19-40`) |
| Whitespace check (CI parity) | `git diff --check` (+ `git diff --check <base>...HEAD` when a base exists, `ci.yml:30-46`) | instant | Before every commit |
| Local install (only if downstream consumer needs the jar) | `mvn -B -ntp -f infra-plane/pom.xml clean install` (`CONTRIBUTING.md:31`) | ~full build | Not required by this initiative — no SDK/QRE rebuild needed (server-only changes) |

**Notes:**

- `mvn clean verify` does **not** run jcstress (profile-gated by design, `pom.xml:56-66,248-272`).
- There is no failsafe plugin, no `application*.properties`/`yml`, no integration-test source set — surefire is the only test runner.
- CI (`.github/workflows/ci.yml`) has three jobs: `verify` (core install + `clean verify`), `docs` (`check-docs.sh`), `vulnerability-scan` (Trivy fs, HIGH/CRITICAL; fails on push/`main-dev`, report-only on PR). Internal purpose branches are **not** CI-exposed — the workflow comment (`ci.yml:138-145`) prescribes local verification; since this initiative commits locally only, **local `clean verify` + `check-docs.sh` green is the de-facto gate**.
- JaCoCo report lands at `infra-plane/target/site/jacoco/index.html` (`CONTRIBUTING.md:24`).

### Wave-gate vs full-gate assignment

- **Cheap wave-gates (per step):** `test-compile` / `-DskipTests compile`; `-Dtest=<TouchedTest>`; `git diff --check`; docs `check-links.py`+`check-freshness.py` when docs touched; `docker compose config --quiet` when docker touched.
- **Full gates (per wave/stage boundary):** `clean verify`; `check-docs.sh` (all four stages — mermaid needs `npm ci` tooling present); `-Pjcstress verify` smoke after concurrency steps; final full `clean verify` + `check-docs.sh` + jcstress before publication.

---

## 2. Control / operational surface — expected new env knobs

DP-3510 §7 rule: **every new L2-configurable env var ships with** (a) a configurations module, (b) a per-role env builder registered as an additional module / BuilderRegistry entry, (c) a `*-stats` terminal command printing EVERY effective value, (d) a verified reload path. Existing registration points in this repo:

- **Module:** `modules/InfraPlanePerformanceModule.java` (immutable `public final` fields, `getAreSet()`, `SECURITY_LOCK` policy hooks) — extend it, or add a sibling module (e.g. `InfraPlaneApiModule`/`InfraPlaneSecurityModule`) for a distinct concern.
- **Builder:** `builders/env/modules/InfraPlanePerformanceModuleBuilder.java` — all-or-nothing `ProcessingResult` group parse via `LxEnvironmentInt.parse*`; registered in `BuilderRegistry` under `L2DataLoadController.INFRA_PLANE_PERFORMANCE_MODULE_KEY = "infra-plane-performance"` (`loaders/L2DataLoadController.java:22,43-50,102-128`).
- **Loader wiring:** `loaders/L2DataLoadController.loadEnvData()` (`:37-70`) — perf knobs are **non-fatal** (bad env → defaults + warning). Note: `$ rb-modules` re-runs this whole controller via `InfraPlaneBuildModulesCommand` → `SpringRuntimeModule.rebuildConfigurationModules()` (`commands/modules/InfraPlaneBuildModulesCommand.java`, `modules/SpringRuntimeModule.java:222+`) — that IS the reload path; verify each new module participates (upsert via `ModuleManager.addModule/replaceModule`, mirror `upsertPerformanceModule` `:130-143`).
- **Stats command:** `commands/status/InfraPlanePerformanceStatsCommand.java` prints every knob into `LinkedHashMap` → `Output.printSection`, registered as `$ iperf-stats` in `setters/L1CommandSetter.setStatusCommands` (`L1CommandSetter.java:235-253`). New knobs either extend this command's rows or get a new `*StatsCommand` + `terminal.placeCommand` registration.
- **Registration test:** `src/test/java/.../commands/L1CommandRegistrationTest.java` asserts the command set — update it for any new command.

### Expected knobs (from the four audits — final names are planner/implementer decisions, defaults must be safe)

| Concern (audit finding) | Candidate env var(s) | Surface notes |
|---|---|---|
| Many-ops cardinality caps (api §3.5, perf F3) | `INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST`, `INFRA_PLANE_UNIVERSAL_MAX_DOCS_PER_REQUEST` (or one shared `..._MAX_ITEMS_PER_REQUEST`) | int, `>=1`, small default (e.g. 1000–10000); reject over-cap with WARNING result |
| Collection-existence cache (perf F1, api §4.7) | `INFRA_PLANE_NAMESPACE_CACHE_TTL_MS`, `INFRA_PLANE_NAMESPACE_CACHE_MAX_SIZE` | bounds the per-request `listDatabaseNames`/`listCollectionNames` fix; `-1`-style disable option consistent with `SAVED_ENTITIES_MAX_SIZE` convention |
| Client-driven index policy (perf F4) | `INFRA_PLANE_UNIVERSAL_SCAN_INDEX_MODE` (`AUTO`/`REQUIRE_EXISTING`/`OFF`) or `INFRA_PLANE_UNIVERSAL_SCAN_INDEX_ALLOWLIST` | string enum parse; default must preserve current auto-ensure behavior or deliberately change it — BC note: tightening default is a behavior change, flag for user |
| Bulk-write ordering / honest results (concurrency F5, api §3.3) | possibly `INFRA_PLANE_UNIVERSAL_BULK_ORDERED` (boolean) | only if remediation keeps unordered opt-in; may be code-only |
| Mongo pool tuning (perf F7) | `MONGO_DB_POOL_MAX_SIZE`, `MONGO_DB_POOL_MIN_SIZE`, `MONGO_DB_POOL_MAX_WAIT_MS`, `MONGO_DB_SOCKET_TIMEOUT_MS` (names TBD) | **Careful:** these belong to the `MONGO_DB_*` group parsed by `MongoDBModule_EnvLoader` whose members are *required when `MONGO_DB_USE=true`* (`docs/2.0.0/arguments/README.md` boot contract). New pool knobs must be **optional with defaults**, NOT folded into the required group — parse them in a separate optional block or a new builder so `MONGO_DB_USE=false` and existing deployments are unaffected |
| Auth-failure rate limiting / lockout (api §3.2, §4.8) | `INFRA_PLANE_AUTH_MAX_FAILURES`, `INFRA_PLANE_AUTH_LOCKOUT_MS` (names TBD) | security-relevant mutable state → must be concurrency-correct (atomic counters, bounded maps per §3 invariants); stats + reload required |
| Saved-entity sweep amortization (perf F2) | `INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS` (if kept env-tunable; may be code-only constant) | if env-exposed, joins the perf builder group |
| Request/body size caps at servlet layer (perf F9, api §3.5) | likely `server.tomcat.*`/`server.max-http-*` via `SpringBootApplicationRunner.DEFAULT_PROPERTIES` (`SpringBootApplicationRunner.java:19-22`) — **not** env knobs unless deliberately exposed; document choice | if env-exposed (`SERVER_*` relaxed binding already works via core env), still needs preset/doc surfaces |
| `INFRA_PLANE_ADMIN_DATABASES` stats gap (surface-drift §3.4) | none — existing var; add its effective value to a stats command (extend `iperf-stats` or new `$ ip-sec-stats`) | read per-request today (`SecurityController.java:34-35,58-63`); stats must reflect effective value, reload already works |

**Decision rule for planners:** knobs affecting only `InfraPlanePerformanceModule` consumers extend that module/builder/`iperf-stats`; security/auth knobs warrant a separate module+builder+stats command (cleaner concern split, mirrors `SECURITY_LOCK` precedent). Every new var also needs the full doc/preset surface in §3/§4 below — budget one step per var-group, not per var.

---

## 3. Docs / preset / test remediation steps (from `research/surface-drift-audit.md`)

### 3.1 Stale "18 env vars" → 20 (CONFIRMED, 5 locations)

Real count: **20** infra-plane-owned vars (4 `MONGO_DB_*` connection + 5 collection/db names + 5 secrets + 6 `INFRA_PLANE_*`). `docs/2.0.0/arguments/` already ships exactly 20 per-var pages; `docs/reference/configuration/README.md`'s own tables enumerate 20 rows — the "18" prose predates `INFRA_PLANE_ADMIN_DATABASES` + `INFRA_PLANE_BINARY_MAX_BYTES`.

| File:line | Current text | Fix |
|---|---|---|
| `docs/reference/configuration/README.md:9` | "the **18 variables owned by this repository**" | → 20 (also re-verify the whole page's counts after new §2 knobs land) |
| `docs/reference/README.md:10` | "all 18 infra-plane-owned variables" | → updated count |
| `docs/development/onboarding.md:109` and `:162` | "(18 infra-plane-owned variables)", "all 18 …" | → updated count |
| `docs/guides/getting-started.md:66` | "all 18 infra-plane-owned variables" | → updated count |
| `docs/guides/integration/docker.md:60` | "the 18 infra-plane-owned variables" | → updated count |

⚠️ Do NOT touch `docs/reference/configuration/README.md:182` — that "18" counts core-owned `FILE_LOGGING_*` vars, a different (possibly correct) figure; verify against core docs before editing.

**Acceptance:** `grep -rn "18 infra-plane\|18 variables owned" docs/` returns zero stale hits; every touched evergreen page keeps a valid `**Last verified:** 2.0.0-beta-01 — <date>` footer (freshness lint enforces, `tools/docs/check-freshness.py`); `check-docs.sh` green. If §2 lands new vars first, write the final count once — sequence this fix AFTER env-knob steps to avoid double-editing.

### 3.2 docker/env-presets missing `network.env` + `clients.env`

`docker/java-21/docker-compose.yml:19-40` references **11** `env_file` entries; every `docker/env-presets/<9 presets>/` ships only 9 — no `network.env`, no `clients.env` — so `NETWORK_MODULE_*`/`SSL_*`/`mTLS_*`/`KEY_STORE_*`/`TRUST_STORE_*`/`CLIENTS_MODULE_*`/`BUILD_*_HTTP_CLIENT`/`HTTP_*` cannot be expressed per-preset even though `secured/`/`vault/` run Phase-2 modules (`MAIN_MODULE_CORE_AUTO_START=true`). `docker/java-21/infra-plane-env/` ships both `*.example` files — template complete, presets lag. `docker/env-presets/README.md` header claims "the nine `env_file` entries" — stale.

**Fix options (planner decision — recommend adding the files):**

- **Preferred:** add `network.env` + `clients.env` to all 9 preset dirs (18 new files), modeled on `docker/java-21/infra-plane-env/network.env.example`/`clients.env.example` (and the `.filled` variants), with per-scenario values consistent with each preset's README row (e.g. `secured/` gets TLS-ready commented keystore vars; `dev-trust-all/` gets its trust-all client vars — several already live in `clients.env`-equivalent names inside existing preset files? verify before duplicating); update `docker/env-presets/README.md` "nine"→"eleven" and per-preset docs.
- **Alternative (if omission is intentional):** document the exclusion explicitly in `docker/env-presets/README.md` and each preset's notes; still fix the stale "nine env_file entries" phrasing to describe 9-of-11.

**Acceptance:** `ls docker/env-presets/*/ | sort -u` shows the chosen file set consistently across all 9 presets; `docker compose config --quiet` still exits 0 (compose resolves `infra-plane-env/` copies, presets are source material); README count claim matches reality; every preset `.env`'s sibling `.md`/doc claims stay accurate. Cross-check against QRE preset convention (`apps/quant-research-engine/docker/`) per §10 protocol.

### 3.3 Zero tests on legacy CRUD stack + SecurityController ownership methods

Confirmed gaps (`surface-drift-audit.md` §4.2): no tests for `Base_Controller`, `Configs/Services/Tokens/ServiceReports_Controller`, the four CRUD services, the four CRUD repository impls, `SecurityController.{approveConfigOwnerShip,approveServiceReportOwnerShip,approveTokenOwnerShip,hasPermittionForActionInCollection,hasAccessForConfig,hasAccessForServiceReport,isAuthorizedTokenUsage}` (`security/SecurityController.java:84-270`), 15 `commands/entities/{list,purge,reload}/*Command` wrappers, `EndPointModule`, `L2DataLoadController`, misc models/tools.

**Remediation approach (low-friction, interface-enforced):** in-memory fakes already exist and implement the `*RepositoryInt` interfaces — `execution/Fake{Configs,Services,ServiceReports,Tokens}Repository.java`, `FakeSavedEntityStore`, `RepositoryTestFakes`/`WriteTestFakes`/`BinaryTestFakes` — so repo/service tests compile-fail on interface drift (the §8 mirror rule is compiler-enforced).

Suggested step grouping (each independently reviewable):

1. `SecurityController` unit tests — ownership matrix (authorized/denied/null-list/inactive-target) for all six methods; mirrors existing `SecurityControllerTest.java:39-123` hash-matrix style.
2. CRUD service tests (`Configs_Service`, `Services_Service`, `Tokens_Service`, `ServiceReports_Service`) — permission-denied paths, happy paths via fakes, `fetchOwnedList`/`fetchOwnedById` filters; **must include a regression test for the `ServiceReports_Service.fetchOwnedList` always-error bug** (`ServiceReports_Service.java:132-156`) once fixed.
3. CRUD repository impl tests against driver-level fakes (`RepositoryTestFakes`) — place/replace/remove semantics, `mongoOp` error mapping.
4. Controller tests for the 5 untested controllers — header/param validation, `ProcessingResult` envelope; note `Tokens_Controller` `id`-header quirk.
5. Command-wrapper smoke tests for `entities/{list,purge,reload}` commands (workloads/tasks already tested).

**Acceptance:** new tests under `infra-plane/src/test/java/io/github/dp3510/infra_plane/` mirroring package structure; `mvn -B -ntp -f infra-plane/pom.xml test` green; JaCoCo report shows the previously-zero packages now covered; every security-denial branch emits the right `LogStatus` (SECURITY vs WARNING inconsistency at `ServiceReports_Service.java:125` is a known defect — fix or test-as-is per step decision).

### 3.4 `docs/service/security-model.md` stale constant-time claim

`docs/service/security-model.md:171-176` claims `isServiceAuthorized` uses plain `String.equals` at `SecurityController.java:101` — code now uses constant-time `AuthHashSupport.compareAuthHashes` (`SecurityController.java:170`, `tools/AuthHashSupport.java:55-79`). The `sec-auth-hash-compare` plan landed; doc not updated.

**Fix:** rewrite the "Non-constant-time hash compare" bullet to describe the constant-time compare (and any new auth-hardening from §2, e.g. rate limiting) — the doc must describe ACTUALLY landed behavior per docs-gate rule. Also fix `Universal_Controller.java:37`'s stale `// TEMPORALLY NO SECURE LAYERS` comment if the security step touches that file (docs already flag it, `docs/api/interfaces/endpoints.md:213-220`).

**Acceptance:** doc text matches `SecurityController.java` + `AuthHashSupport.java` line-cited reality; `check-docs.sh` green; `Last verified` footer bumped.

### 3.5 Sequencing note

Docs-count fix (3.1), preset fix (3.2), and security-model doc fix (3.4) should land **after** the code remediation waves they describe, so docs describe final behavior — but the "18→20" count must be written against the FINAL var set including §2 knobs.

---

## 4. Data contracts — sync surfaces for any API contract change

Every endpoint/contract change must stay consistent across ALL of these (verified locations):

| Surface | Path | What to sync |
|---|---|---|
| Server constants | `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/EndPointModule.java` (`ROOT_END_POINT="/infra-plane"`, all path constants) | any new/renamed/removed endpoint path |
| Server controllers | `controllers/*.java` (6 files, 47 endpoints today) | mappings, headers, params, body shapes |
| Endpoint reference doc | `docs/api/interfaces/endpoints.md` — "47 mapped endpoints across 6 controllers" header claim (`:5-9`), per-endpoint tables, auth-header conventions, error-envelope section | recount + rewrite affected sections; keep `Last verified` footer fresh |
| API companion docs | `docs/api/interfaces/{services,repositories}.md`, `docs/api/components/auth-hash-support.md`, `docs/api/README.md` | contract-level changes (headers, envelope, auth model) |
| SDK mirror (read-only root — changes need user approval / separate repo step) | `sdks/infra-plane-integration-sdk/.../modules/EndPointModule.java` (29 constants, verified verbatim match) + `request_builders/*.java` + `InfraPlaneAdapter.java` | SDK constants must equal server paths; **SDK is a different repo — any required SDK change is an escalation/open question, not an in-scope edit** |
| REST example | `expl/downstream/rest-api.example.http` | add/adjust example calls for new endpoints; keep paths exact |
| Expl expectations | `expl/downstream/integration-expectations.md`, `expl/environment/*.env.example` (7 files), `expl/vault/`, `expl/docker/` | env-var additions (§2) → new/updated `.env.example`; behavior changes → expectations text |
| Preset documents | `presets/infra-plane/*.json` (6 files: service-×3, config, report, token templates), `presets/import.sh`, `presets/README.md` | document-shape changes (e.g. `authHashKey` handling, new required fields, ownership model changes from the §3.1 privilege-escalation fix) |
| Service/security docs | `docs/service/{security-model,data-models,module-security,saved-entities,secrets-management}.md`, `docs/architecture/` | auth model, ownership semantics, cache-coherence contract (concurrency F3/F14), error contract |
| Env-var docs | `docs/2.0.0/arguments/{infra-plane,mongodb,collections,secrets}/` (one page per var — 20 today), `docs/2.0.0/arguments/README.md` index tables, `docs/reference/configuration/README.md` | every new §2 var: new argument page + index row + reference-table row + count fixes |
| Docker env surfaces | `docker/env-presets/*/infra-plane.env` (+ `network.env`/`clients.env` per §3.2), `docker/{development,production-balanced,production-memory-bound}/app-env/infra-plane.env` + `.env.md` siblings, `docker/java-21/infra-plane-env/infra-plane.env.example` + `.filled` | every new var in every preset that carries `INFRA_PLANE_*` (6 vars today, optional ones commented) |
| Changelog | `CHANGELOG.md` (`2.0.0-beta-01 — Unreleased`) | every user-visible API/behavior/env change |

**BC gate:** any endpoint removal/rename, request/response shape change, auth-semantics tightening (e.g. stripping `authHashKey` from `Service_Model` responses, restricting management-collection writes), or env-var semantic change is a **backward-compatibility decision requiring explicit user approval** per protocol §5 — the api-security audit's HIGH findings (§3.1 privilege escalation, §3.2 credential handling) likely force such changes; planners must surface them as open questions, not silently design around them.

---

## 5. Publication plan

- **Branch:** `main-dev` — already checked out and clean except plan artifacts (`git status`: `M plan/README.md`, `?? plan/infra-audit-hardening/`; the `plan/README.md` modification is the orchestrator's index update — leave it out of implementation commits or include only if the orchestrator directs).
- **Scope:** local commits only. **No push, no PR, no merge to `main`** — each publication step requires its own explicit user request (protocol §1, AGENTS.md).
- **Commit split by concern** (each commit = one coherent concern, capitalized message ending with a period, per protocol §1; order so earlier commits provide APIs later commits use):

  1. `Security hardening: …` — SecurityController ownership/admin-tier fixes, authHashKey stripping, rate limiting, error-contract unification (`@ControllerAdvice`), token-surface cleanup. May be split further (e.g. privilege-escalation fix vs credential-transport fix) if large.
  2. `Concurrency fixes: …` — cached-model mutation (F1), MongoDBModule atomic publication (F2), cache-coherence ordering (F3), repo TOCTOU/bulk semantics (F4/F5), secret `char[]` sweep (F12).
  3. `Performance optimizations: …` — namespace-existence cache (F1 perf), Saved* sweep amortization (F2), request caps (F3), index policy (F4), batched reload (F5), pool tuning (F7), servlet limits (F9).
  4. `API contract changes: …` — only if approved; endpoint additions/removals, new universal operations.
  5. `Tests: …` — CRUD stack + SecurityController coverage, new concurrency/jcstress scenarios.
  6. `Docs and configuration: …` — env-var count fixes, security-model doc, presets (env-presets + infra-plane.env), `docs/2.0.0/arguments/` pages, expl/, CHANGELOG, `Last verified` footers.
- Env/config knobs introduced in commits 1–3 must have their doc/preset surfaces land no later than commit 6 — prefer splitting knob-doc updates into the same commit as the knob when the step is small, else the final docs commit must be verified complete by the §11 audit.
- **Pre-commit gates per commit:** `git diff --check`; `mvn -B -ntp -f infra-plane/pom.xml clean verify` green at each stage boundary (not necessarily every commit if commits are stacked on one verified tree — record evidence in STATUS.md); `bash tools/docs/check-docs.sh` green before the docs commit and at the end.
- **Final stage:** §11 env/config consistency audit (below) + full verification evidence logged in `STATUS.md` before reporting to user.

---

## 6. Env/config consistency audit checklist (§11, tailored)

Run at end of task, after code lands, before publication report. For every env var / config input the remediation adds or changes:

**Code extraction (mechanical):**

- [ ] Grep `infra-plane/src/main/java` for every `environment.parse*(`, `environment.get(`, flag-helper (`isJvmLivenessFlagEnabled`/`isShutdownModeFlagEnabled`) literal — produce the authoritative var list (baseline today: 20 app vars + `TRUST_STORE_PWD`/`KEY_STORE_PWD`/`MAIN_MODULE_NEVER_TERMINATE_MODE` core-owned).
- [ ] Confirm each new var has: builder parse site, module field + getter, stats-command row, reload participation (`L2DataLoadController`/`rb-modules` path), all-or-nothing group semantics documented.

**Surface diff (both directions):**

- [ ] `docs/2.0.0/arguments/` — one page per var; index tables in `arguments/README.md` updated; counts in `docs/reference/configuration/README.md`, `docs/reference/README.md`, `docs/development/onboarding.md`, `docs/guides/getting-started.md`, `docs/guides/integration/docker.md` all equal the real count.
- [ ] `expl/environment/*.env.example` — every app var present (commented reference style).
- [ ] `docker/env-presets/*/{infra-plane,network,clients}.env`, `docker/{development,production-balanced,production-memory-bound}/app-env/`, `docker/java-21/infra-plane-env/*.example(.filled)` — every deployment-relevant var present; optional vars commented per convention.
- [ ] `presets/infra-plane/*.json` + `presets/import.sh` — document-shape/namespace consistency.
- [ ] Upstream parity: diff consumed core/SDK surface against latest `main-dev` of `sdks/core` + `sdks/infra-plane-integration-sdk` (152 core vars baseline per surface-drift §2.1; SDK `INFR_VAULT_*` ownership unchanged).
- [ ] No preset/doc carries a var the code no longer parses (dead-var check — baseline was clean).
- [ ] `docs/service/security-model.md`, `docs/api/interfaces/endpoints.md` describe landed behavior only (constant-time compare, endpoint count, auth model, error contract).
- [ ] `docker compose config --quiet` exit 0; `git diff --check` clean.

**Output:** report in chat + append evidence entry to `plan/infra-audit-hardening/STATUS.md` verification log (command, date, result). Any mismatch = defect: fix in scope or escalate to user — never leave drift silently.

---

## Open questions (for PLAN.md / user)

1. **BC breaks:** api-security HIGH findings (management-collection privilege escalation, `authHashKey` disclosure, cleartext `Auth-Clear-Key`) almost certainly require API/behavior breaks (stripping fields, new permission tier, possibly new endpoints). Which subset is approved? SDK (`infra-plane-integration-sdk`) and QRE consumers may need coordinated changes — cross-repo edits are out of this initiative's write scope.
2. **env-presets:** add `network.env`+`clients.env` to all 9 presets (recommended) vs document intentional omission?
3. **New-knob grouping:** extend `InfraPlanePerformanceModule` vs new security/api module — affects stats-command naming (`$ iperf-stats` vs new).
4. **Index-policy default:** `INFRA_PLANE_UNIVERSAL_SCAN_INDEX_*` tightening changes current auto-ensure behavior — is a behavior change acceptable by default or opt-in?
5. **Token `_id` convention** (raw vs SHA-256) unresolved in research — blocks Tokens CRUD test expectations.
6. **Multi-instance deployment** assumption (single writer for `Saved*` caches) — confirm before documenting cache-coherence contract.

## Assumptions

- Local-only workflow: CI does not run on local commits; `clean verify` + `check-docs.sh` (+ jcstress for concurrency steps) is the verification bar.
- `docs/2.0.0/` is the living current-version doc tree (despite freshness-lint exemption) — new env vars get argument pages there, matching the existing 20-page convention.
- New env knobs follow the `INFRA_PLANE_*` prefix and the perf-builder all-or-nothing non-fatal pattern unless they belong to the required `MONGO_DB_*` group (pool knobs must stay optional).
- Step/commit numbering above is indicative; the master PLAN.md owns the authoritative step decomposition.
