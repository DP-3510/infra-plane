# core-resync-5 — STATUS

Initiative: re-sync infra-plane to core `2.0.0-beta-01-SNAPSHOT` @ `5eb98ff`
(20 commits past `db1d491`). Same pipeline as resync-2/3/4.

Work type: `impr`. Purpose branch: `dev`.

Target root (write): `/home/main/Projects/Repositories/own/apps/infra-plane`.
Authorized read-only roots: `/home/main/Projects/Repositories/own/sdks/core`
(@ `origin/main` = `5eb98ff`), `/home/main/Projects/Repositories/own/apps/quant-research-engine` (preset reference convention).

## Core delta db1d491..5eb98ff (researched by orchestrator)

- **Env surface 149 → 152 core vars** (core index `docs/reference/configuration/README.md`):
  - `MAIN_MODULE_*` 4 → 6: added `MAIN_MODULE_FAILSAFE_MODE` (bootstrap-failure
    keep-alive + shutdown suppression while bootstrap window open) and
    `MAIN_MODULE_NEVER_TERMINATE_MODE` (suppresses ALL status!=0 shutdowns
    for app lifetime; read at shutdown-call time).
  - New family row: `CORE_DEFAULT_PRESET_FALLBACK` (ModuleBuilderControllerModule,
    Phase 1+2) — failed module build falls back to builder's
    `LxBuildableInt.buildDefaultPreset()` (default method → infra-plane's
    `InfraPlanePerformanceModuleBuilder` unaffected, no code change).
- **FileLoggingModule.ensureLogFileSuffix**: core now owns the `.log`
  suffix — file-name vars are normalized (suffix appended when missing);
  differ-checks compare normalized names. Preset values already end `.log`
  → no value change; docs note needed.
- **Survivable shutdown modes** (`784fb3c`): FAILSAFE now genuinely works —
  `ShutdownControllerModule.shutdown(status!=0)` is suppressed when
  `MAIN_MODULE_FAILSAFE_MODE=true` and (keep-alive engaged OR no normal
  terminal session). infra-plane `Main` needs NO code change; preset `.md`
  caveat "failsafe does not stay usable" is now STALE → correct it.
- **Console gating** (`84c353f`): `DEBUGGING_MODULE_CORE_EVENT_OUT_PUT` now
  gates CORE-category console events AND-ed with per-status `*_OUT_PUT`.
- Perf fallback fix (`a04e0d1`/`93dd9d0`): null perf deps resolve platform
  defaults — the GC-monitor bug reported earlier is fixed in core.
- Version unchanged: `2.0.0-beta-01-SNAPSHOT`; CI checks out core `main`
  and `mvn install`s it → picks up automatically.

## Steps

| Step | Stage | State | Agent | Review | Notes |
|------|-------|-------|-------|--------|-------|
| rs5-00 | N0 | DONE | orchestrator | — | core@5eb98ff install OK (skipTests); infra-plane mvn clean verify BUILD SUCCESS, 128 tests 0 fail |
| rs5-01 | N1 | APPROVED | implementer | APPROVED r1 | env surface: java-21 examples, env-presets ×9, docker presets ×3 core-env + main.md, expl ×4, .log suffix notes ×6 — see reviews/rs5-01-review.md |
| rs5-02 | N1 | APPROVED | implementer | APPROVED r1 | docs: 149→152 counts, family table +modules row, core sha citations, failsafe semantics, .log suffix note, CHANGELOG — see reviews/rs5-02-review.md |
| verify | N2 | DONE | orchestrator | — | mvn clean verify 128 tests 0 fail (post-change re-run); check-docs exit 0; compose config ×3 OK |
| pub | N3 | DONE | orchestrator | — | 16ede42 env + cf36d5e docs on dev; CI green; PR #14 merged to main 719fd3a |

## Notes

- rs5-01 evidence: `grep -rn "NEVER_TERMINATE\|CORE_DEFAULT_PRESET_FALLBACK"
  docker/ expl/` — all 3 vars present in java-21 main.env(.filled).example,
  all 9 env-presets main.env, all 3 docker preset core-env/main.env (+main.md
  rows), all 4 expl files carrying MAIN_MODULE_* (execution-module and
  infra-plane-performance have none — untouched). `docker compose config -q`
  OK ×3 presets. Var semantics verified against core@origin/main 5eb98ff
  (MainModuleBuilder/ShutdownControllerModule/ModuleBuilderControllerModule,
  FileLoggingModule.ensureLogFileSuffix). `.log`-suffix comments added to
  java-21 file-logging examples, expl file-logging example, and the 3
  deployment core-env/debugging.env; env-presets/*/file-logging.env headers
  don't describe file-name semantics — skipped. docker/README.md needed no
  change (no stale failsafe claim; main.env row already covers MAIN_MODULE_*).
  docker/java-21/README.md does not exist — skipped.
- rs5-01 review (r1, APPROVED): reviewer verified 27-file diff scope
  (docker/+expl/ only), semantics vs core@5eb98ff source
  (ShutdownControllerModule.evaluateShutdownSuppression:185-213,
  ModuleBuilderControllerModule:430/465/485, FileLoggingModule
  .ensureLogFileSuffix:177-187), zero stale failsafe caveats
  (git grep), no uncommented NEVER_TERMINATE=true, `git diff --check`
  clean, `docker compose config -q` OK ×3 presets (reviewer-run).
  Verdict: reviews/rs5-01-review.md.
- rs5-02 evidence: `bash tools/docs/check-docs.sh` → exit 0 (markdownlint 0
  issues, links OK, mermaid OK, freshness OK). Files changed: docs/
  reference/configuration/README.md (152 count, sha `5eb98ff`, arithmetic
  6+1+10+18+3+36+16+3+3+9=105 Phase-1 / 11+5+27=43 Phase-2 / 4 secrets,
  MAIN_MODULE_* row 4→6, new `CORE_DEFAULT_PRESET_FALLBACK` modules row),
  docs/reference/README.md, docs/guides/configuration.md (152, 105, new-var
  bullets), docs/api/components/auth-hash-support.md (sha→`5eb98ff`,
  `Parse.java:285` verified still correct at 5eb98ff), docs/architecture/
  boot-sequence.md (failsafe/never-terminate suppression note after failure
  table), docs/2.0.0/getting-started.md (new MAIN_MODULE_* overrides, `.log`
  suffix normalization note, failsafe troubleshooting bullet),
  docs/2.0.0/arguments/core/README.md (modules pointer row), CHANGELOG.md
  (resync entry). Footers bumped to 2026-12-19 on footer-bearing pages;
  docs/2.0.0/ pages are footer-exempt. Remaining `149`/`db1d491` hits are
  historical CHANGELOG entries only. No tabs/trailing whitespace.
- rs5-02 review (r1, APPROVED): reviewer independently recounted core env
  surface @ origin/main — 152 var pages across 14 `variables/` group dirs;
  parse-call recount in `builders/env/modules/*.java` (146 vars, incl.
  `mTLS_ENABLED` lowercase fix) + 2 call-time vars (`NEVER_TERMINATE_MODE`,
  `CORE_DEFAULT_PRESET_FALLBACK`) + 4 secret-loader vars = 152; Phase split
  105+43+4 verified term-by-term. Semantics verified vs core source:
  `ShutdownControllerModule.java:94,185-194,220-242` (status==0 never
  suppressed, flags re-read at call time), `ModuleBuilderControllerModule
  .java:107,129,430,494,501` (Phase 1+2, default false, WARNING fallback),
  `FileLoggingModule.java:158-161,180-187` (`.log` suffix), `Parse.java:285`
  @ 5eb98ff (`toSha256(String)`). `5eb98ff` citation acceptable —
  `git diff 5eb98ff..540599f` touches only env-example files. Stale sweep
  clean (remaining `149`/`db1d491` = historical CHANGELOG only); no failsafe
  "doesn't work" claims remain. Reviewer-run `check-docs.sh` → exit 0;
  footers bumped on all 5 footer-bearing pages; docs/2.0.0/ exempt.
  Non-blocking: count-method parenthetical slightly loose (2 vars aren't
  builder call sites); guides bullet omits `IS_CUSTOM` (covered elsewhere).
  Verdict: reviews/rs5-02-review.md.
- QRE presets (`quant-research-engine/docker/*`) also lack the 3 new vars —
  consistency rule: new vars have no reference counterpart; infra-plane
  presets ship them documented (`NEVER_TERMINATE=false` opt-in-only,
  `CORE_DEFAULT_PRESET_FALLBACK=false` default). Flag QRE resync to user.

## Ecosystem sweep (user-requested "scan everything", 2026-12-19)

- `apps/quant-research-engine`: PR #22 merged `2033c59` — 3 presets got
  NEVER_TERMINATE=false + CORE_DEFAULT_PRESET_FALLBACK=false + .log-suffix
  note; review APPROVED.
- `other/docker-images`: PR #3 merged `7c113b7` — java-21 core-env main.*
  synced with core 315311e conventions; review APPROVED.
- `sdks/infra-plane-integration-sdk`: SKIPPED — own `plan/core-main-resync-5`
  initiative already in progress (another worker).
- `apps/market-data-collector`, `apps/feature-engine`: SKIPPED — own
  `core-2-ecosystem-realignment` initiatives with dirty working trees
  (active work elsewhere).
