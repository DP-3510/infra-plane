# Review — q03-perf-config (r1)

- Step: q03-perf-config
- Stage: implementation
- Review round: r1
- Date: 2026-12-13
- Verdict: **APPROVED**

## Evidence inspected

- `plan/qre-patterns-rollout/PLAN.md` step q03 (~line 256) and `sections/03-performance-config-module.md` in full (incl. §3.5 cached-resolve contract).
- New files read in full:
  - `infra-plane/src/main/java/io/github/dp3510/infra_plane/additional_modules/configs/InfraPlanePerformanceConfigurations.java`
  - `infra-plane/src/main/java/io/github/dp3510/infra_plane/additional_modules/configs/builders/env/InfraPlanePerformanceConfigurationsBuilder.java`
  - `expl/environment/infra-plane-performance.env.example`
- Wiring diff: `git diff` on `infra-plane/.../AdditionalDataLoadController_Impl.java` (full file re-read).
- Core API cross-check (read-only): `core/tools/Environment.java:74-79,100-105` (`parseInt/parseLong(key, default)` overloads exist), `core/main/ModuleManager.java:284` (`addAdditionalModule` returns boolean).
- Reviewer-produced verification: `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS** (6.3s, TestInfrastructureSmokeTest 2/2 green). Reused implementer smoke evidence for env-parse edge cases (`BATCH_SIZE=abc` → failed result → defaults; `MAX_SIZE=-1` accepted; `BATCH_SIZE=0` → WARNING → defaults) — code path confirmed by inspection.

## Acceptance criteria

| Criterion | Result |
|---|---|
| `clean compile`/`verify` green | PASS — reviewer re-ran `clean verify`, BUILD SUCCESS |
| env example lists all 3 vars with defaults 600000/10000/1000 | PASS — lines 6, 10, 14 (`INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS=600000`, `..._MAX_SIZE=10000`, `..._UNIVERSAL_BATCH_SIZE=1000`) |
| no-arg `SAVED_ENTITIES_MAX_SIZE == 10000` | PASS — line 30; matches user ruling (bounded by default, `-1` escape) |
| invalid `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` → WARNING + defaults, boot continues | PASS — builder range-check logs WARNING and returns null → `processingWithResult` ERROR → caller registers `new InfraPlanePerformanceConfigurations()` non-fatally |

## Spec conformance (sections/03)

- Field names/types/defaults: `SAVED_ENTITIES_IDLE_TTL_MS` long 600000, `SAVED_ENTITIES_MAX_SIZE` int 10000, `UNIVERSAL_BATCH_SIZE` int 1000 — all match §3 table.
- `ARE_SET`: no-arg ctor `false`, full ctor `true` — matches.
- `resolve()`: static, reads `ModuleManager.getAdditionalModules("infra-plane-performance-config")`, WARNING + defaults when absent — matches §3. Uncached per contract (consumers cache; none exist yet — q04/q05 scope).
- Builder: `Environment` ctor injection with null→`ModuleManager.getEnvironment()` fallback (both ctors), per-knob `parseLong/parseInt(KEY, default)` into `...Result` locals, single combined success guard, all-or-nothing (any failure or `UNIVERSAL_BATCH_SIZE <= 0` → null → error result → caller defaults). Static `processing()`/`processing(Environment)`/`processingWithResult()` present.
- Wiring: inside `loadEnvDataWithResult()` after `MongoDBConfigurations_EnvLoader` succeeds; failure of the perf build is non-fatal (defaults registered); `addAdditionalModule` false → WARNING logged, not fatal; return value is the original `mongoDBConfigurationsResult`, preserving prior behavior. Module key `"infra-plane-performance-config"` identical in config, builder usage, and wiring.
- env example: header + one commented line per var with default — matches §6.
- Scope: only the 4 declared touches; other modified files in `git status` belong to q01/q02/q06/q07 steps.

## Findings

None blocking.

## Non-blocking observations

1. `resolve()` casts inside the `try`, so a wrong-type registered module produces an EXCEPTION-status log (not WARNING) before falling back to defaults — spec §3 says "WARNING+defaults fallback when absent/wrong type". Fallback behavior is correct; only the log status differs on the wrong-type path. Cosmetic.
2. Builder local variable `INFRA_PLANE_PERFORMANCE_CONFIGURATIONS` is UPPER_SNAKE — unusual for a local but consistent with the module's naming idiom; harmless.
3. Builder uses an extra `// IMPL` section comment beyond the spec's listed `// VARIABLES`/`// CONSTRUCTORS`/`// OTHER`; consistent with DP-3510 section-comment practice.
4. `git grep` acceptance line cannot pass pre-commit because `expl/environment/` is untracked (`??` in git status) — implementer used plain `grep` and documented this; the vars are verifiably present. Will resolve itself at first commit.

## Follow-up

No further review pass required for q03. q04/q05 must honor the §3.5 cached-resolve contract when consuming `resolve()`.
