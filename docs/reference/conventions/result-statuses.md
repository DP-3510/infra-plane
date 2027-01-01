# ProcessingResult status conventions

Canonical rule for pairing `ProcessingResult.getSuccess()` with `LogStatus` in
infra-plane. `ProcessingResult` and the `LogStatus` enum are owned by core —
`io.github.dp3510.core.tools.debugging.ProcessingResult`
(`core/tools/debugging/ProcessingResult.java:61-76`) — and the **WARNING
success/error split rule** is owned by the core convention page
(`core/docs/reference/conventions/result-statuses.md`). This page records how
the statuses are used **in this codebase**; it does not restate core's rule.

Almost every operational method in `infra-plane/src/main/java` returns
`ProcessingResult<T>`; constructing one emits the log entry, so returning it is
the normal way to report. Callers check `getSuccess()` before `getData()` and
propagate `ProcessingResult.error(...)` upward on failure — see
[STYLE_GUIDE.md](../../../STYLE_GUIDE.md) §2.

## Statuses as used here

| Status | Enum meaning (core) | Usage in infra-plane | Representative call sites |
|--------|--------------------|----------------------|---------------------------|
| `INFO` | Routine operation result | Routine success/load/skip paths | `MongoDBModule_EnvLoader.java:47,88,153`; `L2DataLoadController.java:74` |
| `MESSAGE` | Milestone/progress for the operator | L2 bootstrap milestones and layer banners | `L2AppStarterImpl.java:52,77,78`; `AdditionalSecrets_Loader.java:109` |
| `SECURITY` | Authentication/permission denial | Authz failures in `security/SecurityController` + `security/ValidateAction`, plus the missing-Vault-coordinates refusal | `SecurityController.java:29,56,75,90,98,102`; `AdditionalSecrets_Loader.java:84` |
| `WARNING` | Expected-but-unusual condition | Entity-not-found, cache eviction, cancelled reloads, out-of-range config values, degraded-but-completed outcomes | `QuickEntitiesAccess.java:38`; `SavedServices.java:79`; `execution/SavedEntitiesReloadTask.java:169` (`success(WARNING)` — reload finished with unresolved entities) |
| `ERROR` | Failed precondition or step | Validation failures, missing env vars/secrets, failed registration, refused operations | `MongoDBModule_EnvLoader.java:42,91,146`; `L1CommandSetter.java:32,66` |
| `EXCEPTION` | Caught exception (always with throwable) | The `catch (Exception e)` arm of every `try`-wrapped method | `Main.java:66`; `L2DataLoadController.java:68`; every loader/command catch block |
| `CORE` | Core lifecycle milestone | **Not used in infra-plane** — `grep -rn "LogStatus.CORE" infra-plane/src` → 0 hits. Core lifecycle milestones (`<=== L0 CORE STARTED ===>`, bootstrap/shutdown boundaries) are emitted by core itself; infra-plane's own milestones use `MESSAGE` (`<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>`) | n/a |

Occurrence counts of `LogStatus.<STATUS>` literals across
`infra-plane/src/main/java` (grep, 2026-12-18, post feat-05 jcstress + fix-01
Saved* synchronization): `ERROR` 155, `EXCEPTION` 129, `WARNING` 51,
`SECURITY` 49, `INFO` 88, `MESSAGE` 4, `CORE` 0.

## WARNING split — as applied here

Per the core rule: `error(WARNING)` when the operation was refused/failed or
the target does not exist; `success(WARNING)` when the end-state was reached
but the result is degraded.

- `error(WARNING)` dominates this codebase: missing entities
  (`QuickEntitiesAccess`), cache evictions (`Saved*.java:71` — the put
  succeeded, oldest entries were evicted), out-of-range
  `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`/`INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`
  (`InfraPlanePerformanceModuleBuilder.java:59,64`),
  cancelled reload/purge tasks (`execution/SavedEntitiesReloadTask.java:110,129`,
  `execution/SavedEntitiesPurgeTask.java:99`), the sync drain-budget timeout
  (`execution/SavedEntitiesExecutor.java:232`), and duplicate/missing repository
  entities (`Universal_RepositoryImpl.java:206`,
  `Tokens_RepositoryImpl.java:70`).
- `success(WARNING)` is rare and justified: `execution/SavedEntitiesReloadTask.java:169`
  (reload completed with unresolved entities carried in the result) and
  `L1CommandSetter.java:26` (terminal absent → registration skipped, `false`
  payload — a degraded skip, not a refusal).

## Known inconsistency (documented, not a defect to fix here)

Permission denials are **mostly** `error(SECURITY)` via `SecurityController` /
`ValidateAction`, but a few service-layer checks emit `error(WARNING,
"Access denied.")` instead — e.g. `ServiceReports_Service.java:128`. Both are
`error(...)` results so callers branch identically on `getSuccess()`; only the
console/file-log severity label differs. New code should prefer `SECURITY` for
auth/permission denials per the enum contract.

## Caller guidance

- Branch on `getSuccess()` for "did the operation happen"; branch on
  `getData()`/`getLogStatus()` when a degraded success needs different handling.
- Validators log their own concrete `ProcessingResult.error(...)` immediately
  before returning `false`; the caller then returns its own higher-level error
  (usually `"Cannot proceed, ..."` or `"Wrong input args."`). Do not emit a
  second line for the same failure — the callee already logged it.
- Secrets (`char[]`) must never be interpolated into any message — see
  [../configuration/README.md](../configuration/README.md#secrets-handling).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-21
