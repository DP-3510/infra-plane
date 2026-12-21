# core-latest-sync — STATUS

Initiative: sync infra-plane to latest core (`origin/main` = `1f940de`,
6 commits past resync-5 target `5eb98ff`): survivable liveness modes,
OkHttp trust-all HTTP client, preset/env-example updates, docs.

Work type: `impr`. Purpose branch: `dev`.

**Initiative state: APPROVED (user gate 2026-12-20) — cleared for execution.**

Target root (write): `/home/main/Projects/Repositories/own/apps/infra-plane`.
Authorized read-only roots: `/home/main/Projects/Repositories/own/sdks/core`
(@ `origin/main` = `1f940de`), `/home/main/Projects/Repositories/own/apps/quant-research-engine` (preset convention reference), `/home/main/Projects/Repositories/own/docker-images` (template reference if needed).

## Delta 5eb98ff..1f940de (orchestrator pre-scan)

- `315311e` env examples: `MAIN_MODULE_NEVER_TERMINATE_MODE`,
  `CORE_DEFAULT_PRESET_FALLBACK` documented (vars themselves landed in
  resync-5 range).
- `ebe964c` OkHttp-backed `TrustEveryOneHttpClientImpl` (763 lines) +
  okhttp dep in core pom — infra-plane uses TRUST_EVERY_ONE_HTTP_CLIENT
  fallback for remote secrets; adoption/packaging impact TBD.
- `d2566ae`+`e69f68a` JVM liveness sentinel / never-terminate workability
  + tests.
- `5b9890c`/`c8ff009` docs/license — no code impact.

## Steps

| Step | Stage | State | Agent | Review | Notes |
|------|-------|-------|-------|--------|-------|
| baseline-verify | expl | IMPLEMENTED | implementer | — | core@1f940de install + mvn clean verify baseline + okhttp-in-jar + 152 recount — GO |
| preset-env-sync | implementation | REVIEWED→APPROVED | implementer | APPROVED r1 | docker/+expl/ comments, stamps→1f940de, trust-all hostname nuance + java-21 EXPANSION (11 env groups) — resumed after implementer kill, partial work audited + completed; review: reviews/preset-env-review.md |
| docs-sync | docs | REVIEWED→APPROVED | implementer | APPROVED | resumed partial work: audited all 13 pre-edited files, completed remainder, sweeps green, check-docs OK; reviewer re-ran sweeps + check-docs + compose count — all claims verified vs core 1f940de |
| final-verify | expl | IMPLEMENTED | implementer | — | full gate re-run: mvn verify + check-docs + compose config — GO |

## Planning record

- PLAN.md + sections/{core-delta-impact,preset-env-sync,docs-sync,
  verification}.md written 2026-12-20 by planner.
- Key planner-verified findings (sections/core-delta-impact.md):
  - **Zero production-code changes expected.** Sentinel engages on
    FAILSAFE or NEVER_TERMINATE after `BASIC_STARTED`
    (`CoreStarterModule.java:160-164`); NEVER_TERMINATE also engages
    non-daemon terminal keep-alive at bootstrap (`:177-182`).
  - infra-plane `initTerminal(false)` (`Main.java:42`) no-ops when the
    keep-alive already created the terminal; `terminal.start()`
    (`Main.java:68`) hits the "already running" early return — verified
    safe (`ModuleManager.java:1138-1146`, `TerminalModule.java:251-252`).
  - FAILSAFE suppression is inert once a normal terminal session exists
    (`ShutdownControllerModule.evaluateShutdownSuppression`) — for
    infra-plane that means bootstrap-window-only protection; docs must
    say so.
  - Trust-all client now bypasses hostname/SAN verification too (was
    chain-only); SEC-001 double opt-in unchanged; okhttp compile-scope →
    transitive, no pom change.
  - No new infra-plane test needed: no code changed; client covered by
    core's `TrustEveryOneHttpClientImplTest`; loader fallback order
    unchanged (`ModuleManager.getPreferredHttpClient`).
- Open questions for user gate (PLAN.md §14): java-21 partial surface,
  INFR_VAULT parity, perf.env recount (likely stale — ~36 already),
  sentinel comments in presets, optional boot smoke.

## Reviews

- `reviews/docs-sync-review.md` — **APPROVED** (independent reviewer,
  2026-12-20). All docs/+CHANGELOG claims re-verified against core
  `1f940de` source: trust-all hostname/SAN bypass
  (`TrustEveryOneHttpClientImpl.java:140-153`), sentinel engagement
  (`CoreStarterModule.java:160-182`), FAILSAFE bootstrap-window
  suppression (`ShutdownControllerModule.java:199-256`), 152-var count
  (core index + per-var page count re-run = 152). Reviewer ran the
  `non-daemon|keeps the JVM|daemon thread` and trust-all sweeps
  independently — no stale carrier; `check-docs.sh` exit 0;
  `docker-compose.yml` confirmed at 11 env_file entries so the
  eleven-group doc claim is true. Diff scope docs/+CHANGELOG only.
  Non-blocking nits noted in the verdict file.
- `reviews/critic-ecosystem.md` — **CHANGES** (ecosystem-correctness lens,
  2026-12-20). Core thesis verified correct (no-code-change decision,
  sentinel/terminal interaction, shutdown suppression, okhttp transitivity,
  preset spot-checks all confirmed against core `1f940de` + infra-plane
  `dev`). Three required corrections: (F1) `sections/verification.md:30`
  wrong core docs path (`core/core/docs/...` → `core/docs/...`);
  (F2) `verification.md:13` mislabels `origin/main` tip as `c8ff009`
  (actual tip `1f940de`, merge of `c8ff009`); (F3) `*.filled.env.example`
  files intentionally carry uncommented `NEVER_TERMINATE_MODE=true` /
  `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true` and conflict with the preset
  step's acceptance grep — needs an explicit whitelist. Planner revision
  required; targeted re-check sufficient, no full second round needed.
- `reviews/critic-completeness.md` — **CHANGES_REQUESTED** (completeness +
  verification-realism lens, 2026-12-20). F1 docs-sync inventory misses
  JVM-keep-alive narrative surfaces made stale by the non-daemon
  `jvm-liveness-sentinel` (`docs/operations/terminal.md:19,161`,
  `docs/guides/getting-started.md:118-119`,
  `docs/2.0.0/components/README.md:24`,
  `docs/testing/guarantees-registry.md:90`,
  `docs/architecture/boot-sequence.md:78-81,156-158`); F2
  `verification.md:30` `grep -c ""` counts lines, not the 152 vars;
  F3-F5 minor (phantom env-presets hash stamp, `docker/README.md:95`,
  app-env//expl-downstream//Category-F verify-only gaps, java-21 compose
  "if present" hedge). Corroborates ecosystem-review F1/F2 on
  verification.md and adds the filled-example whitelist concern
  independently. Planner revision required.

## Amendment log (user gate, 2026-12-20)

- PLAN approved for execution (`impr`, purpose branch `dev`).
- **java-21 surface: EXPANDED** (user override of planner recommendation).
  `docker/java-21/infra-plane-env/` goes 9→11 env groups covering ALL
  core-owned families. Layout (PLAN.md §3, preset-env-sync.md §C):
  NEW `network.env(.example/.filled)` (11 vars: NETWORK_MODULE_IS_CUSTOM,
  SSL_*/mTLS_*/KEY_STORE_*/TRUST_STORE_*) and `clients.env(.example/.filled)`
  (27 vars: full HTTP-client family incl. trust-all triple + SEC-001
  override); FOLD `DEBUGGING_MODULE_*`(10)→`file-logging.env`,
  `ROOT_PROTECTION_*`(3)→`main.env`, core secrets
  (`KEY_STORE_PWD`/`TRUST_STORE_PWD`/`NTW_VAULT_SECRET_*`)→`secrets.env`;
  `docker-compose.yml` +2 `required:false` env_file entries;
  `docker/README.md` table + deferral paragraph rewritten; env-presets
  keep their 9-file layout (families already covered inside existing
  files — no new files there).
- **Smoke test DEFERRED** — optional manual runbook item only, not a
  publication gate.
- **INFR_VAULT_SECRET_***: commented parity placeholders kept (accepted).
- PLAN.md §14 open questions all resolved; §3/§6/§11/acceptance updated;
  docs-sync gained `docs/guides/integration/docker.md` nine→eleven update.

## Revision log

- 2026-12-20 — planner revision after critic round 1 (both CHANGES verdicts
  addressed; details in PLAN.md/sections diffs):
  - `sections/verification.md`: fixed core docs path
    (`sdks/core/docs/...`); fixed `origin/main` expectation to
    `1f940de...` (merge of dev `c8ff009`); replaced `grep -c ""` line count
    with per-variable page count (`find .../variables -mindepth 2
    -name '*.md' ! -name 'README.md' | wc -l`, verified = 152); core root
    recorded read-only — `git fetch` only, no checkout, gated by
    `git diff --stat c8ff009 origin/main` empty-tree check (verified empty);
    java-21 compose check unconditional + `required: false` caveat; added
    `dependency:tree` okhttp/okio/kotlin-stdlib BOM check.
  - `sections/preset-env-sync.md`: removed nonexistent env-presets
    "verified at core @hash" stamp claim; added `docker/README.md:95`
    trust-all action; added `app-env/` (24 files) + `expl/downstream/`
    verify-only entries; whitelisted `*.filled.env.example`
    (`main.filled:35`, `vault.filled:45-47` intentionally uncommented) in
    hard rules; added `core-env/main.md` FAILSAFE/NEVER_TERMINATE
    keep-alive row re-verification note.
  - `sections/docs-sync.md`: new "what keeps the JVM alive" section —
    sentinel is a second non-daemon pin; explicit entries
    `docs/operations/terminal.md:19,161`,
    `docs/guides/getting-started.md:118-119`,
    `docs/2.0.0/components/README.md:24`,
    `docs/testing/guarantees-registry.md:90`,
    `boot-sequence.md:78-81,156-158`; verify-only entries
    `migration.md:44`, `secrets-management.md:52`,
    `arguments/README.md:62`; acceptance requires the
    `non-daemon|keeps the JVM|daemon thread` grep sweep.
  - `PLAN.md`: baseline-verify, preset-env-sync, docs-sync acceptance and
    docs-sync goal updated to match.
  - `sections/core-delta-impact.md`: okhttp/kotlin-stdlib BOM residual-risk
    note added.
- 2026-12-20 — planner fix after critic recheck
  (`reviews/critic-recheck.md`, one blocking defect): PLAN.md §12
  verification-plan command block still said `git checkout origin/main`
  in the read-only core root — replaced with the fetch-only sequence
  (`git fetch origin` + `git rev-parse origin/main` + empty
  `git diff --stat c8ff009 origin/main` gate), matching
  `sections/verification.md`; also added the unconditional java-21 compose
  check and a pointer marking verification.md authoritative.

- `reviews/critic-recheck.md` — **CHANGES_REQUESTED** (targeted round-2
  re-check, 2026-12-20). All 8 round-1 findings verified FIXED against
  actual repos/docs (core path, origin/main=1f940de, env count=152
  re-executed, filled-example whitelist, all sentinel/JVM-alive carriers
  line-verified, verify-only entries, unconditional compose check,
  dependency:tree BOM check, empty-diff gate). ONE residual defect: R1 —
  `PLAN.md:328` §12 still shows `git checkout origin/main` in the core
  root, contradicting the revision's read-only-core invariant
  (`PLAN.md:233-235`, `verification.md:10-15`, STATUS.md:10). One-line fix
  required; spot-check after planner edit suffices, no full round 3.

## Verification evidence

### docs-sync review (reviewer, 2026-12-20)

- Re-verified core claims at read-only worktree `c8ff009` (≡ `origin/main`
  `1f940de`): `TrustEveryOneHttpClientImpl.java:140-153` (hostnameVerifier
  always-true = real SAN/hostname bypass), `CoreStarterModule.java:160-182`
  (sentinel on either flag after `BASIC_STARTED`; NEVER_TERMINATE keep-alive
  at bootstrap, FAILSAFE failure-path only),
  `ShutdownControllerModule.java:199-256` (NEVER_TERMINATE lifetime
  suppression; FAILSAFE only while
  `isKeepAliveTerminalEngaged() || !isNormalTerminalSessionEstablished()`),
  `JvmLivenessSentinelModule.java` (non-daemon, 30 s poll, exits on
  interrupt/SHUTTING_DOWN/TERMINATED, never initiates shutdown),
  `ModuleManager.java:1138-1151` (`initTerminal` early-return),
  `Parse.java:285` (`toSha256(String)` intact).
- Env count re-run: core index `:10` = 152; per-var page count = 152.
- Reviewer-run sweeps: `non-daemon|keeps the JVM|daemon thread` (24 hits,
  all qualified or bare), `TRUST_EVERY_ONE|trust-all|trust every`
  (2 carriers, both updated), `FAILSAFE|NEVER_TERMINATE` (all qualified).
- `bash tools/docs/check-docs.sh` → exit 0 (markdownlint 148 files,
  links/mermaid/freshness OK).
- `docker/java-21/docker-compose.yml` → 11 `env_file` path entries;
  `docs/guides/integration/docker.md` eleven-group claim verified true.
- Footers: all touched evergreen pages `2.0.0-beta-01 — 2026-12-20`;
  `docs/2.0.0/**` has no `Last verified` footers (exemption consistent).
- Verdict: APPROVED — `reviews/docs-sync-review.md`.

### baseline-verify (implementer, 2026-12-20)

- Core sync target check (read-only root, fetch only, no checkout):
  `git rev-parse HEAD` = `c8ff00990ff78133ddaf0809430fff3c1da6be43`;
  `git rev-parse origin/main` = `1f940dea439d493ce1db88318cf2b3355d51a2e0`;
  `git diff --stat c8ff009 origin/main` → EMPTY (trees identical,
  worktree build == origin/main content).
- Core build/install: `mvn -B -ntp -f core/pom.xml clean install -DskipTests`
  → BUILD SUCCESS (21.8 s); installed `core-2.0.0-beta-01-SNAPSHOT` to
  local `.m2`.
- Infra-plane baseline: `mvn -B -ntp -f ./infra-plane/pom.xml clean verify`
  → BUILD SUCCESS (18.7 s); **Tests run: 217, Failures: 0, Errors: 0,
  Skipped: 0** (matches ~217 expectation). Tree was clean on `dev`
  (`## dev...origin/dev`).
- OkHttp transitivity: `unzip -l infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar`
  → `okhttp-jvm-5.5.1.jar`, `kotlin-stdlib-2.4.21.jar`,
  `okio-jvm-3.18.1.jar` under `BOOT-INF/lib/`;
  `dependency:tree` shows `com.squareup.okhttp3:okhttp-jvm:5.5.1:compile`
  → `kotlin-stdlib:2.4.21` + `okio-jvm:3.18.1` — no pom change needed.
- Env surface: `find .../docs/reference/configuration/variables -mindepth 2
  -name '*.md' ! -name 'README.md' | wc -l` → **152**; declaration at
  `core/docs/reference/configuration/README.md:10` — "152 variables".
- Docs gate: `bash tools/docs/check-docs.sh` → exit 0
  ("docs checks: OK"; markdownlint 148 files 0 issues, links OK,
  mermaid OK, freshness OK).
- Verdict: **GO** — all baseline gates green, proceed to `preset-env-sync`.

### docs-sync (implementer, 2026-12-20, resumed after killed predecessor)

- Resumed with ~13 partially-edited files already in the working tree;
  audited every diff against `sections/docs-sync.md` and core `1f940de`
  source (worktree `c8ff009`, trees identical per baseline-verify) — all
  pre-existing edits verified correct, none reverted.
- Completed remainder: `docs/guides/configuration.md` FAILSAFE bullet
  refined to include the keep-alive-engaged disjunct
  (`ShutdownControllerModule.java:219-221` — FAILSAFE suppresses while
  `isKeepAliveTerminalEngaged() || !isNormalTerminalSessionEstablished()`).
- Claims verified against landed code: sentinel engages after
  `BASIC_STARTED` when either survivable flag is set
  (`CoreStarterModule.java:160-164`); NEVER_TERMINATE engages the
  non-daemon terminal keep-alive at bootstrap, FAILSAFE keeps it
  failure-path only (`CoreStarterModule.java:166-182`);
  `toSha256(String)` still at `Parse.java:285` (auth-hash-support citation
  `1f940de` confirmed).
- Required sweeps executed:
  `grep -rniE "non-daemon|keeps the JVM|daemon thread" docs/` — every hit
  either already carries the sentinel/second-pin qualification or is a
  bare non-absolute mention (`boot-sequence.md:35` mermaid label,
  `2.0.0/getting-started.md:105` startup-order line); no stale absolute
  claims remain.
  `grep -rniE "TRUST_EVERY_ONE|trust-all|trust every" docs/` — only
  carriers are `guarantees-registry.md:39` and
  `2.0.0/arguments/core/README.md:62-67`, both updated with the
  hostname/SAN-bypass nuance.
  `grep -rniE "FAILSAFE|NEVER_TERMINATE" docs/` — all carriers qualified.
- Verify-only entries confirmed unchanged and still accurate:
  `docs/2.0.0/migration.md:44` (env-rename history),
  `docs/service/secrets-management.md:52` (secrets tables),
  `docs/2.0.0/arguments/README.md:62` (`NTW_VAULT_*` scope),
  `docs/reference/README.md:10` (152 count still correct),
  `docs/architecture/README.md` + `module-orientation.md` (no stale
  absolute JVM-alive claims), root `README.md` (no affected content).
- Footer check: all touched evergreen pages carry
  `**Last verified:** 2.0.0-beta-01 — 2026-12-20`; `docs/2.0.0/**` carries
  no footers (exempt convention confirmed).
- CHANGELOG: `1f940de` resync entry present under `### Added`
  (`CHANGELOG.md:70-83`), matching resync-5 entry style.
- Docs gate: `bash tools/docs/check-docs.sh` → exit 0 (markdownlint 148
  files 0 issues, links OK, mermaid OK 16 blocks, freshness OK).
- **Cross-step dependency note:** `docs/guides/integration/docker.md` now
  documents eleven env groups (`network`, `clients` added) per the amended
  plan — `docker/java-21/infra-plane-env/` still shows 9 groups in the
  working tree; `preset-env-sync` (parallel agent) must land the new
  files for the doc to be true at acceptance.
- **RESOLVED 2026-12-20:** `preset-env-sync` landed — `docker/java-21/`
  now has 11 env groups (`network.env(.example/.filled)` +
  `clients.env(.example/.filled)` added; compose env_file 9→11), so the
  eleven-group doc claim is true at acceptance.

### preset-env-sync (implementer, 2026-12-20, resumed after kill)

Continued a killed implementer's partial work (~20 modified files under
`docker/` already present). Audited every partial edit against
`sections/preset-env-sync.md` — all correct, kept as-is — then completed
the java-21 expansion and `expl/` surfaces.

**Audit of inherited partial work (verified, no rework needed):**
- `docker/env-presets/`: sentinel comment added to all 9 `*/main.env`;
  `dev-trust-all/vault.env` + `env-presets/README.md` trust-all wording now
  states chain-of-trust AND hostname/SAN bypass; `secured/`+`vault/`
  `vault.env` verified — they never described the bypass scope, no fix
  needed; `env-presets/README.md` core-docs path citations still valid;
  no per-preset READMEs exist (only the top README).
- `docker/{development,production-balanced,production-memory-bound}/`:
  `core-env/clients.env` + `clients.md` trust-all hostname nuance;
  `core-env/main.md` FAILSAFE/NEVER_TERMINATE rows rewritten with the
  bootstrap-window/sentinel distinction (matches
  `CoreStarterModule.java:160-182` semantics); `development/README.md`
  stamp `5eb98ff`→`1f940de` + sentinel note. Production preset
  READMEs/compose.md/.env.md carry no survivable/trust-all prose — nothing
  stale. `app-env/` 24 files (4 env + 4 md × 3 presets) verified —
  infra-plane-owned vars only, no delta impact, untouched.
- Preset `core-env/main.env` files are bare assignments (no stale
  comments); `secrets.env`/`network.env`/etc. untouched per verify-only.

**New files (java-21 expansion):**
- `docker/java-21/infra-plane-env/network.env.example` +
  `network.filled.env.example` — 10 network vars (`MAIN_MODULE_APP_PORT`
  stays in `main.env` per spec; spec's "(11 vars)" counted it).
- `docker/java-21/infra-plane-env/clients.env.example` +
  `clients.filled.env.example` — full 27-var family; filled carries the
  SEC-001 trust-all triple uncommented (`BUILD_*=true`, `OVERRIDE=true`,
  `FALLBACK=true`) as the whitelisted feature example with hostname-bypass
  warning.

**Folds (example + filled variants):**
- `file-logging.env(.example/.filled)` += `DEBUGGING_MODULE_*` (10 vars;
  commented placeholders in `.example`, all-true feature values in
  `.filled`); stamp `core@db1d491`→`core@1f940de`.
- `main.env(.example/.filled)` += `ROOT_PROTECTION_*` (3 vars; commented
  in `.example`, `STRICT_PROTECTION`/`4` in `.filled` per secured-preset
  precedent).
- `secrets.env.example` += commented core-secrets block
  (`KEY_STORE_PWD`/`TRUST_STORE_PWD`/`NTW_VAULT_SECRET_*`, `REPLACE_ME`
  style, `INFR_VAULT_SECRET_*` stays out); `secrets.filled.env.example` +=
  same keys with obvious fake values per the file's warning contract.
- `vault.env.example` += pointer that the full client family lives in
  `clients.env.example` (commented subset kept per spec);
  `vault.filled.env.example` client block REMOVED → pointer (deviation D1).

**Compose + docs:**
- `docker/java-21/docker-compose.yml` +2 `required: false` env_file
  entries (`network.env`, `clients.env` after `vault.env`) → 11.
- `docker/README.md`: stamp `db1d491`→`1f940de`; env-group table gained
  `network.env`/`clients.env` rows and updated
  `main`/`secrets`/`vault`/`file-logging` rows; deferral paragraph
  rewritten (template now covers the full core env surface, pointer to
  core `docs/2.0.0/arguments/` kept); env-presets wording corrected
  (nine-file layout kept, families folded into existing files); trust-all
  hostname/SAN nuance added.
- `expl/environment/vault-secrets.env.example` trust-all comment hostname
  nuance; `expl/vault/vault-expectations.md` SEC-001 paragraph
  hostname/SAN bypass; `expl/docker/java-21-template-expectations.md`
  item 5 rewritten for 11 env groups + trust-all nuance in secret
  section; `expl/README.md` trust-all nuance. `expl/environment/` other 5
  files + `expl/downstream/` verified only — `Parse.toSha256` citation
  confirmed still present in core
  (`core/src/main/java/io/github/dp3510/core/tools/Parse.java`).

**Verification:**
- `docker compose -f docker/java-21/docker-compose.yml config -q` → OK;
  same for `development`, `production-balanced`,
  `production-memory-bound` presets → all OK.
- `bash tools/docs/check-docs.sh` → exit 0 ("docs checks: OK"; markdownlint
  148 files 0 issues, links/mermaid/freshness OK).
- `git diff --check` → clean; no uncommented
  `NEVER_TERMINATE_MODE=true`/`TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true`
  in non-filled `docker/java-21` env examples (grep empty).
- Var parity: `clients.env(.example/.filled)` both carry the same 27 var
  names; `network.*` carry the same 10 (`.example` comments the 6 optional
  coordinate/mTLS vars per template convention).

### preset-env-sync (reviewer, 2026-12-20)

- Verdict **APPROVED** — `reviews/preset-env-review.md`.
- Reviewer-run evidence: `docker compose config -q` green for
  `java-21` (11 env_file entries confirmed) + all 3 deployment presets;
  `bash tools/docs/check-docs.sh` exit 0; `git diff --check` clean;
  stale-hash grep (`db1d491|5eb98ff`) zero hits under `docker/`+`expl/`;
  uncommented `=true` survivable/trust-all grep hits only whitelisted
  filled examples + `dev-trust-all/`; cross-stem duplicate-var scan over
  `infra-plane-env/*.env.example` empty (D1 invariant holds);
  `DEBUGGING_MODULE_*` defaults claim verified against core
  `DebuggingModuleBuilder.java:37-48`.
- Deviations D1/D2/D3 audited — all justified, correctly recorded.
- Non-blocking notes in the review file (network.filled custom values vs
  dev reference — consistent with filled-example convention;
  expl/README "JDK client" wording still accurate; wave-1 steps share the
  working tree — keep commits split at publication).

## Deviations

- docs-sync: added the "(or a keep-alive session is engaged)" disjunct to
  the `FAILSAFE_MODE` bullet in `docs/guides/configuration.md` — within the
  approved plan's stated semantics
  (`sections/docs-sync.md` FAILSAFE definition), no design change; made by
  the resumed implementer 2026-12-20.
- preset-env-sync D1: `docker/java-21/infra-plane-env/vault.filled.env.example`
  — the plan text assumed the client-policy block was "commented", but the
  FILLED variant carried the full client family UNCOMMENTED. Keeping it
  would define the same 20+ variables in two `env_file` entries
  (`vault.env` + `clients.env`) where compose merge order silently shadows
  one set. Removed the block, left a pointer to
  `clients.filled.env.example` (now the canonical home, carrying the
  whitelisted uncommented trust-all feature example with SEC-001 +
  hostname-bypass comments). `vault.env.example` keeps its commented
  subset per spec. Self-approved as the only consistent reading of "the
  full client family lives in `clients.env`"; flagged for reviewer.
- preset-env-sync D2: spec §C said network.env has "(11 vars)" but also
  said `MAIN_MODULE_APP_PORT` stays in `main.env` — implemented the 10
  remaining vars; the port is documented via comments in the network
  files.
- preset-env-sync D3: `secrets.filled.env.example` carries the core
  secrets UNCOMMENTED with obvious fake values (consistent with that
  file's "all variables set" contract and WARNING header);
  `secrets.env.example` keeps them commented `REPLACE_ME` placeholders.

### final-verify (implementer, 2026-12-20)

Full gate re-run on the final working tree — all green.

- Core sync-target re-check (read-only root, fetch only):
  `git rev-parse origin/main` = `1f940dea439d493ce1db88318cf2b3355d51a2e0`;
  `git rev-parse HEAD` = `c8ff00990ff78133ddaf0809430fff3c1da6be43`;
  `git diff --stat c8ff009 origin/main` → EMPTY (worktree build ==
  origin/main content).
- Full build+test: `mvn -B -ntp -f ./infra-plane/pom.xml clean verify`
  → **BUILD SUCCESS** (17.996 s); **Tests run: 217, Failures: 0,
  Errors: 0, Skipped: 0**; repackaged
  `infra-plane-2.0.0-beta-01-SNAPSHOT.jar` produced. (The EXCEPTION/ERROR
  lines in the log are expected negative-path output inside module-rebuild
  command tests, not build failures.)
- Docs gate: `bash tools/docs/check-docs.sh` → exit 0
  ("docs checks: OK"; markdownlint 148 files 0 issues, links OK,
  mermaid OK 16 blocks, freshness OK).
- Compose validity: `docker compose config -q` → OK for
  `docker/java-21/docker-compose.yml`, `docker/development/`,
  `docker/production-balanced/`, `docker/production-memory-bound/`
  (all four).
- `git diff --check` → clean.
- `git status` scope audit → only `docker/`, `expl/`, `docs/`,
  `CHANGELOG.md` modified plus 4 new untracked java-21 env examples
  (`clients.env.example`, `clients.filled.env.example`,
  `network.env.example`, `network.filled.env.example`); no stray files.
  (`plan/` does not appear in `git status` — plan tree is untracked by
  design.)
- Preset greps re-run:
  `MAIN_MODULE_NEVER_TERMINATE_MODE` → 21 files; `CORE_DEFAULT_PRESET_FALLBACK`
  → 21 files; `db1d491|5eb98ff` under `docker/`+`expl/` → zero hits;
  `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true` hits only whitelisted carriers
  (filled examples, `dev-trust-all`, prose README/expectations).
- Preset spot re-verify (3 random): `minimal`, `secured`, `mongo-auth`
  `main.env` all carry the identical survivable block —
  `FAILSAFE_MODE=true`, `NEVER_TERMINATE_MODE=false`,
  `CORE_DEFAULT_PRESET_FALLBACK=false` plus the
  `jvm-liveness-sentinel` comment. Full sweep over all 9
  `env-presets/*/main.env` confirms uniform values.

**Verdict: GO — all final-gate checks green; initiative ready for
publication (split commits by wave on purpose branch `dev`).**

## Publication record

- 2026-12-20 — initiative COMPLETE. All 4 steps APPROVED (preset-env-sync
  + docs-sync round 1; final-verify GO). Split commits on `dev`:
  `f444168` presets/env examples (39 files, java-21 9→11 env groups),
  `30714e9` docs (13 files). Pushed `dev`, CI run 50554475172 green.
  PR #17 merged to `main` as `db5586c`. Notes: two wave-2 implementer
  agents were lost to a Devin Desktop stop mid-step; fresh implementers
  resumed from the partial working tree (audit-then-complete), all work
  verified by independent reviewers. Optional dev-trust-all boot smoke
  deferred per user gate.
