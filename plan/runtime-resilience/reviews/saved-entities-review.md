# Review — saved-entities-guards (round 1)

- Step id: saved-entities-guards
- Stage: implementation
- Review round: 1
- Date: 2026-12-19
- Reviewer: independent reviewer subagent

## Verdict: APPROVED

## Evidence inspected

- `plan/runtime-resilience/PLAN.md` §11 step `saved-entities-guards` (lines
  269-282) — acceptance criteria.
- `plan/runtime-resilience/sections/design-decisions.md` §3 (lines 124-166).
- `plan/runtime-resilience/STATUS.md` — implementer deviation note
  (lines 77-86) and verification log (line 91).
- `git diff` of the two in-scope files:
  - `infra-plane/src/main/java/io/github/dp3510/infra_plane/execution/SavedEntitiesExecutor.java`
    (+25 lines: two imports + precondition block in `reload()` only).
  - `infra-plane/src/main/java/io/github/dp3510/infra_plane/tools/QuickEntitiesAccess.java`
    (+8/-1: brace-wrapped WARNING branch in `fetchRequiredModule`).
- Full reads: `SavedEntitiesExecutor.java` (363 lines), `QuickEntitiesAccess.java`
  (105 lines), `SpringRuntimeModule.java` (`get()` lines 140-148,
  `isRunning()` lines 55-59), `MongoDBModule.java` statics
  (`MONGO_DB_USE` is `Boolean` line 8, `WERE_LOADED` is `boolean` line 25).
- Callers of `QuickEntitiesAccess`: `Saved{Services,Configs,ServiceReports,
  Tokens}.java:151`, four `Saved*StoreAdapter.java:56`,
  `SecurityController.java` (10 call sites), `ServiceReports_Service.java`,
  `Configs_Service.java` — all treat null as a normal outcome; signature
  and return contract unchanged.
- Callers of `SavedEntitiesExecutor`: four `ReloadSaved*Command` /
  `PurgeSaved*Command` — signatures unchanged, `ProcessingResult` contract
  unchanged.
- Circular-dependency check: `grep execution` over `modules/` → no matches;
  `SpringRuntimeModule` imports only `repositories/interfaces/*` (no
  `execution` import in `repositories/interfaces/` either). Direction is
  one-way `execution → modules`.
- Compile (run by reviewer):
  `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0.

## Findings

Blocking: none.

Non-blocking observations:

1. `fetchRequiredModule` now emits a WARNING on every call while the repo
   module is absent — during a stopped context, security checks
   (`SecurityController`) could log repeatedly per request. This is the
   intended observability improvement per design §3 and matches the
   file's existing log-per-miss idiom; no rate-limiting was required by the
   plan.
2. The new WARNING branch discards the `ProcessingResult` (log-for-side-
   effect), consistent with the established pattern at lines 44/62/80/98 of
   the same file and the codebase's ProcessingResult discipline.
3. Guard ordering matches design §3: spring-context check first, then the
   effective-mongo check. The residual limitation (USE=true but client build
   failed still passes the statics guard) is documented inline at
   `SavedEntitiesExecutor.java:82-87` and in design §3 — accepted.
4. `purge()` body is byte-identical to before (diff touches only the
   `reload()` precondition block); it stays RAM-only and unguarded per the
   recorded orchestrator decision.

## Verification against acceptance criteria

- `reload()` returns ERROR before workload registration when
  `SpringRuntimeModule.get()` is null/`!isRunning()` OR mongo is
  effectively unavailable: PASS — guard at `SavedEntitiesExecutor.java:88-98`
  runs inside `ENGINE_LOCK` before `new SavedEntitiesReloadWorkload`,
  `ensureWorkloadRegistered`, and `runWorkloadSync`; no cache-emptying path
  remains when the guard fails (the wipe lives in the workload task, which
  is never registered or run).
- Guard uses `Boolean.TRUE.equals(MongoDBModule.MONGO_DB_USE) &&
  MongoDBModule.WERE_LOADED` semantics (negated correctly): PASS —
  `MONGO_DB_USE` is `Boolean` so `Boolean.TRUE.equals` is required and
  correct; `WERE_LOADED` primitive `boolean`.
- `fetchRequiredModule` logs a distinct WARNING when the repo module is
  absent: PASS — message names the module class and states the context may
  be stopped, distinct from the per-entity "does not exist" WARNINGs.
- `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` passes: PASS (exit 0,
  verified by reviewer; `-Werror`-clean since the build has no warnings
  surfaced).
- `purge()` unchanged: PASS.
- Git diff scope: the two files contain exactly the planned changes; the
  other modified files in `git status` belong to parallel steps
  (spring-restart et al.) and are out of this review's scope.

## Follow-up

No further review pass required for this step. Known test impact
(`SavedEntitiesExecutorEngineTest` reload cases now hit the guard without a
registered `SpringRuntimeModule`/mongo statics) is already recorded in
STATUS.md deviation log and owned by `tests-runtime-hardening` (wave 5) per
the plan — not a defect of this step.
