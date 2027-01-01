# st-07 review — InfraPlanePerformanceModule + stats surface for all new/per-call env keys

- Step: st-07 (implementation stage, review round 2 — re-verification after st-30 landed the `TLS_ENABLED` row in the same stats file and st-17 consumed the `INFRA_PLANE_MANAGEMENT_WRITERS` row)
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected (this round, independently)

- `git status` / `git diff` of the working tree (read-only; no mvn run per wave-gate boundary — `mvn clean verify` GREEN reported by orchestrator).
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/InfraPlanePerformanceModule.java` — full diff: 7 new `public final` fields, getters, no-arg ctor defaults, legacy 6-arg full ctor delegates to new 13-arg terminal ctor with built-in defaults (BC preserved).
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/builders/env/modules/InfraPlanePerformanceModuleBuilder.java` — full diff: all 7 knobs parsed via `environment.parseLong`/`parseInt` into `ProcessingResult`s; the `if` requires ALL 12 results successful before any range check (all-or-nothing); 7 post-parse range checks (`<=0` fails the five positive knobs; `<-1 || ==0` fails the two `*_MAX_SIZE` knobs); every failure returns null → whole build fails.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/status/InfraPlanePerformanceStatsCommand.java` — full diff: prints all 12 module knobs plus `PER_CALL_ENV_KEYS` = `INFRA_PLANE_ADMIN_DATABASES`, `INFRA_PLANE_MANAGEMENT_WRITERS`, `INFRA_PLANE_SCAN_INDEX_POLICY`, `INFRA_PLANE_SCAN_INDEX_FIELDS` resolved live via `ModuleManager.getEnvironment().get(key)` with `"<unset>"` for null env / missing / blank; per-call rows print even on the NOT_REGISTERED path. `TLS_ENABLED` row present but owned by st-30 (ownership table line 95) — not st-07 scope, no conflict.
- st-17 claim verified: `SecurityController.MANAGEMENT_WRITERS_ENV_KEY = "INFRA_PLANE_MANAGEMENT_WRITERS"` (`security/SecurityController.java:50`) is read per-call via `ModuleManager.getEnvironment()` (`:82`), and its stats row is printed by this command's `PER_CALL_ENV_KEYS` — the "already owned by st-07" claim in st-17's STATUS entry is accurate.
- Reload path re-verified in source: `L2DataLoadController.java:48-62,130` → `InfraPlanePerformanceModuleBuilder.build()` → `upsertPerformanceModule`; consumer cache invalidation via `InfraPlaneBuildModulesCommand.invalidatePerformanceCaches` → `resetPerformanceConfig()` seams on `Universal_RepositoryImpl`, `Universal_Service`, `MongoCollectionFactory` (seams landed by consumer steps st-05/st-12/st-16).
- Ownership-table defaults cross-checked (step-decomposition.md:83-93): 300000 / 4096(-1=∞) / 1000 / 10000 / 1000 / 64 / 1024(-1=∞) — all match module no-arg ctor and legacy-ctor delegation literals exactly.
- Test diffs: `InfraPlanePerformanceModuleBuilderTest` (+defaults assert, +all-set custom, +`-1` escape accepted, +`0` rejection on 5 positive knobs, +`0`/`-2`/`-100` rejection on both max-size knobs, +non-numeric rejection on all 7); `InfraPlanePerformanceModuleTest` (+43 lines: default/legacy/extended ctor); `InfraPlanePerformanceStatsCommandTest` (+default rows, +extended-module rows, +`<unset>` without environment, +effective per-call values, +TLS rows from st-30; env-module isolation via `removeModule(LxEnvironmentInt.class)` in setUp/tearDown — correct since `resetForTests` does not unregister it).
- `InfraPlanePerformanceModuleSecurityTest` untouched — spec-listed touch, correctly unmodified since all pre-existing ctor signatures are preserved.

## Acceptance criteria check

1. Each knob: missing→default, invalid→whole-group build failure, boundary values honored — YES (defaults in builder `parse*` fallbacks; all-or-nothing `if`; range checks; `1` passes since only `<=0`/`<-1||==0` rejected).
2. Stats output contains all values (5 existing perf + 7 new perf + 4 per-call env keys) — YES, all 16 rows verified in command source and asserted in tests.
3. `InfraPlanePerformanceModuleBuilderTest` green; `clean verify` green — builder test coverage verified by inspection; wave-gate `mvn clean verify` GREEN per orchestrator (round-1 evidence reused; st-07 files unchanged in scope since).

## Findings

None blocking.

## Non-blocking observations

1. (carried from r1) `InfraPlanePerformanceModule.java:~124` region comment wording was corrected in this diff — the stale "single full ctor" phrasing is gone; the new terminal-ctor comment is accurate. No action.
2. Blank-string `"<unset>"` branch in `effectiveEnvValue` still not directly asserted (null-env and populated paths are). Adequate for acceptance.
3. `ProcessingResult.error(...)` return values discarded in range-check block — pre-existing idiom, errors logged as side effect.
4. `TLS_ENABLED` row in the same command file is st-30's owned surface (its own review pending); it does not affect st-07 acceptance.

## Re-review

Not required — no changes requested.
