# core-latest-sync — PLAN

- Slug: `core-latest-sync`
- Created: 2026-12-20
- Last updated: 2026-12-20
- STATUS: APPROVED

## 2. Goal

Re-verify and re-document infra-plane against core `origin/main` = `1f940de`
(6 commits past the core-resync-5 target `5eb98ff`): the OkHttp-backed
trust-all HTTP client, the JVM liveness sentinel / never-terminate
workability, env-example updates, and all preset/docs surfaces that describe
these behaviors.

One-sentence outcome: infra-plane is verified green on core `1f940de` with
presets, env examples, and docs accurately describing the new trust-all
semantics (real hostname-verification bypass) and the survivable-liveness
sentinel — with **zero production-code changes** expected.

## 3. Scope

Confirmed scope (from research `research/core-delta.md` +
`research/infra-plane-env-inventory.md`, planner-verified against core
`1f940de` source):

- **No new core env vars** in `5eb98ff..1f940de`; env surface stays **152**
  (core `docs/reference/configuration/README.md:10`). No preset gains new
  variables; work is verification + stale-comment/doc corrections.
- **Trust-all client is now truly trust-all**: `TrustEveryOneHttpClientImpl`
  (OkHttp-backed, `core/.../tools/network/TrustEveryOneHttpClientImpl.java`)
  bypasses BOTH chain-of-trust AND HTTPS SAN/hostname verification; the old
  JDK path is gone. SEC-001 double opt-in unchanged
  (`TrustEveryOneHttpClientBuilder.java:25-35`). OkHttp `okhttp-jvm:5.5.1`
  is compile-scope in `core/core/pom.xml:119-123` → lands transitively;
  spring-boot repackage bundles it. **No pom change needed.**
- **JVM liveness sentinel** (`core/.../lifecycle/JvmLivenessSentinelModule.java`):
  single-flight non-daemon `jvm-liveness-sentinel` park thread (30 s poll),
  engaged by `CoreStarterModule` right after `BASIC_STARTED` when
  `MAIN_MODULE_FAILSAFE_MODE` **or** `MAIN_MODULE_NEVER_TERMINATE_MODE`
  parses true (`CoreStarterModule.java:160-164`). NEVER_TERMINATE additionally
  engages `TerminalKeepAliveModule.ensureNonDaemonTerminalAlive()` at
  bootstrap (`:177-182`). Sentinel never initiates shutdown; exits on
  interrupt / `SHUTTING_DOWN` / `TERMINATED`.
- **infra-plane interaction — VERIFIED, no code change**:
  - `Main.java:30` bootstraps core with `startTerminal(false)`; `Main.java:42`
    calls `ModuleManager.initTerminal(false)` → non-daemon terminal.
  - With `NEVER_TERMINATE_MODE=true`, core's keep-alive creates + starts the
    terminal non-daemon DURING core bootstrap (before L2 command
    registration); `ModuleManager.initTerminal(false)` then no-ops
    (`ModuleManager.java:1138-1146` returns when a terminal exists) and
    `terminal.start()` at `Main.java:68` hits the "already running" early
    return (`TerminalModule.java:251-252`). L2 `placeCommand` calls still
    register on the same `TerminalModule` command registry — verified safe.
  - With `FAILSAFE_MODE=true` only: sentinel engages, keep-alive does NOT
    engage at bootstrap (deliberate, `CoreStarterModule.java:168-176`
    comment). Main's normal non-daemon `terminal.start()` sets
    `NORMAL_TERMINAL_SESSION_ESTABLISHED`, after which FAILSAFE suppression
    is permanently inert by design
    (`ShutdownControllerModule.evaluateShutdownSuppression`,
    `ShutdownControllerModule.java:~213-218`: failsafe requires
    `isKeepAliveTerminalEngaged() || !isNormalTerminalSessionEstablished()`).
    FAILSAFE therefore protects only the pre-`terminal.start()` bootstrap
    window — consistent with its documented "bootstrap-failure keep-alive"
    semantics.
  - `NEVER_TERMINATE_MODE=true` suppresses ALL `status != 0` shutdowns for
    the app lifetime regardless of terminal session state — unchanged.
- **Vault fallback path**: infra-plane's only trust-all consumer is
  `AdditionalSecrets_Loader` (`loaders/remote/AdditionalSecrets_Loader.java:86`)
  via `ModuleManager.getPreferredHttpClient()` (CUSTOM→DEFAULT→TRUST_EVERY_ONE,
  `ModuleManager.java:624-633`). Signature and fallback order unchanged →
  **no infra-plane test needed**; the OkHttp client is covered by core's own
  `TrustEveryOneHttpClientImplTest`. The `dev-trust-all/` preset now
  genuinely works against hostname-mismatched/self-signed Vault endpoints
  (previously chain-only — likely silently failing or unused).

Explicit non-goals:

- No changes to `DP-3510/core`, the SDK, or sibling repos (QRE,
  market-data-collector, feature-engine) — ecosystem sweep is a separate
  concern (resync-5 flagged QRE; out of scope here unless the user asks).
- No new env vars, no pom/dependency changes, no `Main.java` or other
  production-code changes (pending baseline verification confirming this).
- **java-21 template EXPANSION — user-approved override (was open
  question 1)**: the 9-file `docker/java-21/infra-plane-env/` family gains
  the missing core families instead of staying partial. Layout decision
  (planner, per docker-preset-consistency rule + per-module `core-env`
  convention + existing env-presets merge precedent):
  - NEW `network.env` + `network.filled.env.example` —
    `NETWORK_MODULE_IS_CUSTOM`, `SSL_ENABLED`, `SSL_CONTEXT_NAME`,
    `TLS_VERSION`, `mTLS_ENABLED`, `KEY_STORE_PATH/TYPE/ALIAS`,
    `TRUST_STORE_PATH/TYPE` (11 vars; `MAIN_MODULE_APP_PORT` stays in
    `main.env`).
  - NEW `clients.env` + `clients.filled.env.example` — the full 27-var
    client family (`CLIENTS_MODULE_IS_CUSTOM`, `BUILD_*_HTTP_CLIENT` ×3,
    per-client `*_HTTP_CLIENT_{CONNECTION_TIME_OUT_MS,FALLBACK_ENABLED,
    TLS_VERSION}` ×3, `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE`,
    `HTTP_REQUESTS_TIME_OUT_MS`, retry sextet, response caps ×2,
    body-reader ×4).
  - FOLD `DEBUGGING_MODULE_*` (10) into `file-logging.env` — same merge
    precedent as `env-presets/*/file-logging.env` and Category-B
    `core-env/debugging.env`.
  - FOLD `ROOT_PROTECTION_*` (3) into `main.env` — it already carries the
    always-built `SECURITY_*` knobs.
  - FOLD core secrets (`KEY_STORE_PWD`, `TRUST_STORE_PWD`, commented
    `NTW_VAULT_SECRET_*`) into `secrets.env` as a new commented section.
  - `docker/java-21/docker-compose.yml` gains 2 `env_file` entries
    (`network.env`, `clients.env`, both `required: false`) → 11 files.
  - `docker/README.md` env-group table + deferral paragraph updated; the
    "not listed above" deferral claim becomes obsolete for this surface.
  - env-presets (9-file) need NO new files — they already cover these
    families inside existing files; only `docker/README.md:84-85` wording
    is adjusted.
- No `INFR_VAULT_SECRET_*` enablement — remains commented parity
  placeholders (user gate: planner recommendation accepted).
- Boot smoke test DEFERRED (user gate) — recorded in non-goals/deferred;
  optional manual check stays in the verification runbook only.

## 4. Current-state constraints

Evidence (paths relative to repo root unless noted; core paths under
`/home/main/Projects/Repositories/own/sdks/core`):

- Presets already carry all survivable vars: `MAIN_MODULE_FAILSAFE_MODE`,
  `MAIN_MODULE_NEVER_TERMINATE_MODE`, `CORE_DEFAULT_PRESET_FALLBACK` present
  in all 9 `docker/env-presets/*/main.env`, all 3
  `docker/{development,production-balanced,production-memory-bound}/core-env/main.env`,
  `docker/java-21/infra-plane-env/main.env(.filled).example`, and
  `expl/environment/*.example` files that carry `MAIN_MODULE_*`
  (research/infra-plane-env-inventory.md §2-§5).
- Trust-all SEC-001 double opt-in already covered:
  `docker/env-presets/dev-trust-all/vault.env:20-22` (both flags true +
  fallback), `vault/` and `secured/` disable explicitly;
  `docker/*/core-env/clients.env` carry the full 27-var client family.
- Two preset layouts coexist (docker-preset-consistency rule,
  `/home/main/.devin/rules/docker-preset-consistency.md`): merged 9-file
  (`env-presets`, `java-21`) vs per-module 15-file
  (`docker/{dev,prod-*}`); QRE `docker/<profile>/` per-module is the
  reference convention — shared var names must carry identical values.
- Stale core-hash citations to refresh where they denote "current core":
  `docker/README.md:43` (`db1d491`), `docker/java-21/infra-plane-env/
  file-logging.env.example:2` (`db1d491`),
  `docs/reference/configuration/README.md:162` (`5eb98ff`),
  `docs/api/components/auth-hash-support.md:10` (`5eb98ff` — verify
  `Parse.java:285` still correct at `1f940de`),
  `docker/development/README.md:72` (`core@5eb98ff`).
- `perf.env.example` recount: ~36 `PERF_*` var names present (planner
  recount 2026-12-20) — the research "~30 vs 36" drift appears stale;
  confirm against core index during the preset step.
- Docs surfaces describing survivable modes / trust-all that may need
  nuance: `docs/2.0.0/getting-started.md:85-86,234`,
  `docs/architecture/boot-sequence.md:196-199`,
  `docs/reference/configuration/README.md:171`,
  `docs/guides/configuration.md:59`,
  `docs/testing/guarantees-registry.md:39`,
  `docs/2.0.0/arguments/core/README.md:29`,
  `expl/vault/vault-expectations.md:52-59`,
  `expl/environment/vault-secrets.env.example:112-118`,
  `docker/env-presets/README.md:26,57`, `docker/*/core-env/clients.md`.
- Trust-all wording nuance needed: several places say "disables certificate
  validation" / "trusts any certificate" — now must also state hostname/SAN
  verification is bypassed (SEC-001 warning strength unchanged or stronger).
- Verification commands (from `.github/workflows/ci.yml` + resync-5
  precedent): `mvn -B -ntp -f ./infra-plane/pom.xml clean verify`,
  `bash tools/docs/check-docs.sh`, `docker compose config -q` per preset.
- Test suite: JUnit 5 only; resync-5 recorded 128 tests, later initiatives
  added more (task brief cites ~217) — exact count recorded at baseline.

## 5. Conventions implementation must follow

- DP-3510 style rule (`/home/main/.codex/skills/dp3510-java-style/SKILL.md`)
  — applies only if a code change proves necessary; this plan expects none.
- `ProcessingResult`/`LogStatus` discipline; no exceptions escaping module
  internals; secrets `char[]`-only (untouched here).
- Preset rule: identical env values for shared var names vs QRE reference;
  document any justified deviation in the sibling `.md`
  (docker-preset-consistency rule §"When creating or changing a preset").
- Docs gate: `bash tools/docs/check-docs.sh` must stay green; touched docs
  pages carry `**Last verified:** 2.0.0-beta-01 — <YYYY-MM-DD>` footers;
  `docs/2.0.0/` pages are footer-exempt (resync-5 evidence).
- Commit messages: short capitalized English sentence ending with a period.
- All changes on `dev` first; never commit to `main`; merge to `main` only
  after green CI on `dev` (repo AGENTS.md).

## 6. Proposed structure

No new files expected. Changed-file domains (disjoint across steps):

- `docker/env-presets/**` (9 presets: `main.env`/`vault.env` comments,
  `README.md` trust-all wording, possible sentinel note in `main.env`
  comment blocks)
- `docker/{development,production-balanced,production-memory-bound}/`
  (`core-env/*.env`+`*.md` comment/stamp fixes, preset `README.md`)
- `docker/java-21/` — EXPANDED per user gate: NEW
  `infra-plane-env/{network,clients}.{env.example,filled.env.example}`
  (4 files), `docker-compose.yml` +2 env_file entries (→11), existing
  `main/file-logging/secrets/vault` example+filled files gain folded
  families, `docker/README.md` table + deferral rewrite.
- `expl/**` (`environment/*.example` comments, `vault/vault-expectations.md`,
  `docker/java-21-template-expectations.md`, `README.md`)
- `docs/**` + `CHANGELOG.md` (counts verification, survivable-liveness
  semantics incl. sentinel, trust-all SEC-001 wording, footers)

Detailed per-step inventories: `sections/preset-env-sync.md`,
`sections/docs-sync.md`, `sections/verification.md`,
`sections/core-delta-impact.md` (verified interaction analysis).

## 7. Ecosystem integration

- Core `1f940de`: consumed as `io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT`
  via CI `mvn install` of core `main` — version string unchanged, picks up
  automatically. OkHttp lands transitively (compile scope); verify in built
  jar during baseline.
- infra-plane-integration-sdk: untouched.
- Sibling services: untouched; QRE preset parity for any value changes is
  checked against `quant-research-engine/docker/<profile>/` per the
  consistency rule (no value changes expected — comments/docs only).
- Cross-repo effect: none; infra-plane `dev` branch only.

## 8. Data contracts

Not relevant — no remote-config keys, remote-report documents, collections,
or env vars added/renamed. The only "contract" surface is documentation of
existing core env vars and SEC-001 trust-all semantics.

## 9. Deployment plan

No deployment-shape change: same jar, same compose files, same env values.
The OkHttp client is bundled by spring-boot repackage automatically.
`dev-trust-all/` preset semantics improve (trust-all now real) — a comment/
docs nuance, not a config change. Deployment = normal `dev` → CI → `main`
promotion per repo AGENTS.md.

## 10. Control and operational surface

- No new commands, endpoints, stats, or collections.
- Operator-visible change worth documenting: a `jvm-liveness-sentinel`
  non-daemon thread appears when `MAIN_MODULE_FAILSAFE_MODE` or
  `MAIN_MODULE_NEVER_TERMINATE_MODE` is true; thread dump / `jstack` will
  show it. It never initiates shutdown.
- With `NEVER_TERMINATE_MODE=true`, the operator terminal is engaged during
  core bootstrap (before L2 command registration completes) — commands
  typed in that window resolve against whatever is registered at invoke
  time; documented behavior, no action needed.
- Logs: sentinel engagement emits a `MESSAGE` line from core; keep-alive
  engagement emits `MESSAGE`; suppression emits `WARNING` — all core-owned,
  unchanged.

## 11. Step decomposition

Wave 0: `baseline-verify` (gate for everything). Wave 1 (parallel, disjoint
`touches`): `preset-env-sync` (`docker/`,`expl/`) and `docs-sync`
(`docs/`,`CHANGELOG.md`). Wave 2: `final-verify`. Live state: `STATUS.md`.

### Step baseline-verify — core install + green baseline + surface recount
- id: baseline-verify
- stage: expl
- title: Install core@1f940de and prove the infra-plane baseline is green
- goal: confirm the starting state before any edit — core `origin/main`
  (`1f940de`, merge of dev `c8ff009`) fetched and confirmed, infra-plane
  `mvn clean verify` green, okhttp/okio transitives present in the built
  jar at BOM-resolved versions, core env count still 152 (per-variable
  page count), exact test count recorded. The core root is READ-ONLY:
  `git fetch` updates refs only — no checkout; the worktree stays at
  `c8ff009`, which `git diff` proves tree-identical to `origin/main`.
- depends_on: []
- touches: [~/.m2 (core install only), plan/core-latest-sync/STATUS.md]
- inputs: [research/core-delta.md, research/infra-plane-env-inventory.md, sections/core-delta-impact.md, sections/verification.md]
- outputs: verification evidence appended to STATUS.md (incl. recorded
  core worktree commit and the empty `git diff c8ff009 origin/main`
  result); go/no-go for the sync steps (if baseline is red, okhttp is
  missing, trees differ, or env count != 152, STOP and escalate).
- acceptance:
  - `cd /home/main/Projects/Repositories/own/sdks/core && git rev-parse origin/main` = `1f940dea...`; `git diff --stat c8ff009 origin/main` is EMPTY.
  - `mvn -B -ntp -f ./core/pom.xml clean install -DskipTests` succeeds (built from the `c8ff009` worktree — identical tree).
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` → BUILD SUCCESS; test count recorded in STATUS.md.
  - `unzip -l infra-plane/target/*.jar | grep -i okhttp` shows okhttp classes bundled; `mvn dependency:tree | grep -iE "okhttp|okio|kotlin-stdlib"` records resolved versions (BOM-shift check).
  - `find /home/main/Projects/Repositories/own/sdks/core/docs/reference/configuration/variables -mindepth 2 -name '*.md' ! -name 'README.md' | wc -l` = 152.
- size: one verification pass

### Step preset-env-sync — preset/env-example comment, stamp, and wording sync
- id: preset-env-sync
- stage: implementation
- title: Sync docker presets, java-21 env examples, and expl env files
- goal: every preset/env-example surface accurately reflects core `1f940de`:
  survivable vars verified present (add only if a gap is found), trust-all
  comments state the real semantics (chain AND hostname/SAN verification
  bypassed, SEC-001 double opt-in unchanged), stale `core@<old-sha>` stamps
  refreshed to `1f940de`, `perf.env` var count reconciled, sentinel thread
  noted in `main.env` survivable-var comments where the file already
  documents the flags — AND the java-21 template expanded to full core-env
  coverage (new `network.env`/`clients.env` families + folded
  DEBUGGING/ROOT_PROTECTION/core-secrets, per §3 layout decision).
  `INFR_VAULT_*` stays commented parity.
- depends_on: [baseline-verify]
- touches: [docker/env-presets/**, docker/development/**, docker/production-balanced/**, docker/production-memory-bound/**, docker/java-21/**, docker/README.md, expl/**]
- inputs: [sections/preset-env-sync.md (full file inventory + per-file actions incl. the java-21 expansion spec), research/infra-plane-env-inventory.md §2-§5, sections/core-delta-impact.md]
- outputs: edited env/comment/README files under `docker/` and `expl/` only.
- acceptance:
  - `grep -rn "NEVER_TERMINATE\|CORE_DEFAULT_PRESET_FALLBACK\|FAILSAFE" docker/ expl/` shows all three vars in every surface that carried `MAIN_MODULE_*` (no regressions).
  - `grep -rn "db1d491\|5eb98ff" docker/ expl/` returns only historical/changelog-context hits or none.
  - `docker compose config -q` succeeds for each of the 3 deployment presets and `docker/java-21/docker-compose.yml` (now 11 env_file entries).
  - java-21 expansion verified: `network.env(.example/.filled)` + `clients.env(.example/.filled)` exist with all 11 + 27 vars respectively; `file-logging.*` carries `DEBUGGING_MODULE_*` (10); `main.*` carries `ROOT_PROTECTION_*` (3); `secrets.*` carries commented `KEY_STORE_PWD`/`TRUST_STORE_PWD`/`NTW_VAULT_SECRET_*`; var names/values match `docker/development/core-env/` reference per docker-preset-consistency rule.
  - No uncommented `NEVER_TERMINATE_MODE=true` or trust-all `OVERRIDE=true`
    in non-filled `.env` files outside `dev-trust-all/` — `*.filled.env.example`
    feature examples (`main.filled.env.example:35`,
    `vault.filled.env.example:45-47`) are whitelisted by design; prose
    mentions anywhere are fine.
  - `git diff --check` clean.
- size: one config-surface concern, enlarged by the approved java-21
  expansion (4 new files + 5 folded files + compose/README updates —
  still mechanical, values mirrored from `core-env/` reference)

### Step docs-sync — narrative docs, guarantees registry, CHANGELOG
- id: docs-sync
- stage: docs
- title: Sync docs/ and CHANGELOG.md to landed core 1f940de behavior
- goal: every docs page describing survivable modes, the trust-all client,
  env counts, core-version citations, OR "what keeps the JVM alive" claims
  matches reality: 152 vars unchanged, FAILSAFE = bootstrap-window-only
  (inert after normal terminal session), NEVER_TERMINATE = lifetime
  suppression + `jvm-liveness-sentinel` non-daemon thread + bootstrap
  keep-alive (a SECOND non-daemon pin — absolute "every other core thread
  is a daemon"/"the terminal thread keeps the JVM alive" claims must be
  qualified), trust-all = chain + hostname bypass under SEC-001 double
  opt-in, CHANGELOG entry added, footers bumped.
- depends_on: [baseline-verify]
- touches: [docs/**, CHANGELOG.md]
- inputs: [sections/docs-sync.md (full file inventory + per-file actions), sections/core-delta-impact.md, research/infra-plane-env-inventory.md §7, landed preset-env-sync state for cross-references]
- outputs: edited files under `docs/` + `CHANGELOG.md` only.
- acceptance:
  - `bash tools/docs/check-docs.sh` exits 0.
  - No stale claims: `grep -rn "chain-only\|certificate validation" docs/` reviewed — trust-all descriptions mention hostname/SAN bypass.
  - `docs/reference/configuration/README.md` still says 152 with arithmetic verified; `5eb98ff`/`db1d491` citations updated to `1f940de` where they denote current core.
  - Stale-claim sweep executed: `grep -rniE "non-daemon|keeps the JVM|daemon thread" docs/` — every hit verified against the terminal-thread + `jvm-liveness-sentinel` two-pin reality.
  - Every touched footer-bearing page has `**Last verified:** 2.0.0-beta-01 — <date>`; `docs/2.0.0/` exempt.
  - CHANGELOG `[2.0.0-beta-01] - Unreleased` gains a core-resync entry.
- size: one docs concern

### Step final-verify — full gate re-run
- id: final-verify
- stage: expl
- title: Re-run the complete verification gate on the synced tree
- goal: prove the finished state — clean verify, docs gate, compose configs,
  preset greps — all green after both sync steps.
- depends_on: [preset-env-sync, docs-sync]
- touches: [plan/core-latest-sync/STATUS.md]
- inputs: [sections/verification.md]
- outputs: verification evidence appended to STATUS.md.
- acceptance:
  - `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` → BUILD SUCCESS, same-or-greater test count, 0 failures.
  - `bash tools/docs/check-docs.sh` → exit 0.
  - `docker compose config -q` OK for all touched presets.
  - Optional (manual, needs MongoDB): boot `dev-trust-all` preset and confirm Vault fetch path still works — record as manual evidence or explicitly deferred.
- size: one verification pass

## 12. Verification plan

Exact commands (CI `.github/workflows/ci.yml` + resync-5 precedent):

```bash
# core root is READ-ONLY: fetch refs only, never checkout — the worktree
# stays at c8ff009 (tree-identical to origin/main, verified by empty diff)
cd /home/main/Projects/Repositories/own/sdks/core
git fetch origin
git rev-parse origin/main        # expect 1f940de... (merge of dev c8ff009)
git diff --stat c8ff009 origin/main   # must be EMPTY
mvn -B -ntp -f ./core/pom.xml clean install -DskipTests

cd /home/main/Projects/Repositories/own/apps/infra-plane
mvn -B -ntp -f ./infra-plane/pom.xml clean verify   # CI verify job
bash tools/docs/check-docs.sh                      # CI docs job
docker compose -f docker/development/docker-compose.yml config -q
docker compose -f docker/production-balanced/docker-compose.yml config -q
docker compose -f docker/production-memory-bound/docker-compose.yml config -q
docker compose -f docker/java-21/docker-compose.yml config -q   # exists; env_file required:false → syntax/interpolation only
```

Full runbook + grep checklists: `sections/verification.md` (authoritative —
includes the env-count `find` command, preset/docs greps, and the optional
manual smoke).

## 13. Publication plan

- Purpose branch: `dev` (public repo; `dev` first — never `main`).
- Commit split (short capitalized sentence ending with a period):
  1. `Synced presets and env examples with core 1f940de.` (preset-env-sync)
  2. `Documented core 1f940de liveness sentinel and trust-all semantics.` (docs-sync)
- Split rationale mirrors resync-5 (env commit + docs commit); if
  preset-env-sync produces zero file changes, only the docs commit lands.
- Push + PR: ONLY on explicit user request. Merge to `main` only on explicit
  user request AND after a green CI run on `dev` (repo AGENTS.md).
- Cost scale: **S** — verification-dominated; expected real edits are
  comments/stamps/docs wording (tens of lines), no code, no new tests.

## 14. Open questions

Resolved at the user gate (2026-12-20):

1. **java-21 surface: EXPANDED** (user override of the planner
   recommendation) — see §3 layout decision; preset-env-sync owns it.
2. **`INFR_VAULT_SECRET_*`**: keep commented parity placeholders —
   accepted.
3. **`perf.env` drift**: resolved — recount confirms ~36 `PERF_*` names;
   preset step reconciles against the core index anyway.
4. **Sentinel comments in presets**: default stands — brief
   `jvm-liveness-sentinel` note in `main.env` survivable-var comment
   blocks where flags are already documented (cosmetic).
5. **Boot smoke**: DEFERRED by user — stays an optional manual runbook
   item in `sections/verification.md`, not a publication gate.

Still open:

- None blocking. If implementation reveals the java-21 expansion needs a
  different file mapping than §3 (e.g. user prefers all-new files over
  folds), record the deviation in STATUS.md — the var inventory is fixed,
  only placement is flexible.
