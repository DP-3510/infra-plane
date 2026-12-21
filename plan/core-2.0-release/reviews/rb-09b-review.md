# Review — rb-09b (round 1)

- Step: rb-09b — `LxBuildableInt` builders, BuilderRegistry, typed module lookups
- Stage: implementation (Wave 3)
- Review round: r1
- Date: 2026-12-16
- Verdict: **APPROVED**

## Evidence inspected

**Core contract sources (read-only):**
- `/tmp/core-2.0-build/core/src/main/java/io/github/dp3510/core/interfaces/LxBuildableInt.java` — `ProcessingResult<T> build()` single-method contract.
- `/tmp/core-2.0-build/core/src/main/java/io/github/dp3510/core/core/BuilderRegistry.java` — `addBuilder(key, builder)`→boolean, `replaceBuilder`→boolean, `getBuilder`→`LxBuildableInt<?>`, `existBuilder`, `removeBuilder`; `requireBuilder` typed variant exists.
- `/tmp/core-2.0-build/core/src/main/java/io/github/dp3510/core/builders/ModuleBuilderControllerModule.java` — `upsertRegisteredBuilder` (lines ~340-367): getBuilder→null?addBuilder : same-class?replaceBuilder:true (foreign builders preserved).
- `/tmp/core-2.0-build/core/src/main/java/io/github/dp3510/core/core/ModuleManager.java` — `getBuilderRegistry()` (line 80), `getModule(Class)` (263), `addModule(Class,T)`→boolean (255), `replaceModule(Class,T)`→boolean (259), `removeModule(Class)` (267), `existModule(Class)` (271); string-key `getModule/addModule/replaceModule/removeModule(String,Object)` legacy accessors still exist but unused here.
- `/tmp/core-2.0-build/core/src/main/java/io/github/dp3510/core/tools/EnvironmentModule.java` — exists (`.of(Map)` used by tests).

**Implementation files:**
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/builders/env/modules/InfraPlanePerformanceModuleBuilder.java` — `implements LxBuildableInt<InfraPlanePerformanceModule>`, `@Override public ProcessingResult<InfraPlanePerformanceModule> build()` (line 70); all-or-nothing parse semantics preserved (any parse failure or `universalBatchSize <= 0` → null → error result); static `processing()/processingWithResult()` helpers fully removed; `build()` wrapped in try/catch returning `ProcessingResult.error(EXCEPTION, ..., e)` per style.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/loaders/L2DataLoadController.java` — `INFRA_PLANE_PERFORMANCE_MODULE_KEY = "infra-plane-performance"` (line 22); `loadEnvData()` registers builder via `registerPerformanceModuleBuilder` (lines 102-128) mirroring core's `upsertRegisteredBuilder` shape: null-registry warning, getBuilder→addBuilder, same-class→replaceBuilder, foreign builder preserved (lines 113-123); module upsert via `existModule/replaceModule/addModule(InfraPlanePerformanceModule.class, …)` (lines 130-143); comment at lines 43-47 explicitly documents that `$ rb-modules` does NOT cover this registration.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/InfraPlanePerformanceModule.java` — `resolve()` now uses `ModuleManager.getModule(InfraPlanePerformanceModule.class)` (line 69); null → warning + defaults; exception → warning via EXCEPTION result + defaults.
- Tests: `builders/env/modules/InfraPlanePerformanceModuleBuilderTest.java` — `.processingWithResult()`/static `processing(env)` → `new Builder(env).build()`; `Environment`→`EnvironmentModule`; all-or-nothing cases unchanged. `modules/InfraPlanePerformanceModuleTest.java` — `removeModule/addModule(Class)`, class renamed `InfraPlanePerformanceModuleTest`; `SavedEntitiesBoundsTest.java` — typed `removeModule/addModule`.

**Independent greps run by reviewer:**
- `grep -rn "LxBuildableInt" infra-plane/src/main/java` → builder implements + `LxBuildableInt<?>` usage in L2DataLoadController. PASS.
- `grep -rn "infra-plane-performance-config\|getAdditionalModules\|addAdditionalModule\|removeAdditionalModule\|setAdditionalModules\|getAdditionalModules" infra-plane/src` → **zero matches**. PASS.
- `grep -rn "rb-modules" infra-plane/src/main/java` → only the limitation comment in L2DataLoadController.java:44. No coverage claim. PASS.
- `git diff --check` + `git diff --cached --check` → clean.

**Verification command run by reviewer (own evidence):**
- `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS**, `Tests run: 26, Failures: 0, Errors: 0`, jacoco report OK, jar repackaged as `infra-plane-2.0.0-beta-01-SNAPSHOT.jar`.

## Acceptance criteria check

1. `LxBuildableInt` grep non-empty; `build()` returns `ProcessingResult<InfraPlanePerformanceModule>` matching core interface signature — **PASS**.
2. `BuilderRegistry` registration present using real core API (`getBuilderRegistry`/`getBuilder`/`addBuilder`/`replaceBuilder`), mirroring `ModuleBuilderControllerModule.upsertRegisteredBuilder` — **PASS**.
3. Typed lookups `ModuleManager.getModule(Class)`/`addModule(Class,T)`/`existModule`/`replaceModule`/`removeModule(Class)` all exist in core 2.0 with matching signatures — **PASS**.
4. String key `"infra-plane-performance-config"` and all `*AdditionalModule*` accessors fully removed — **PASS**.
5. No false `$ rb-modules` claims; comment states the limitation correctly (core iterates fixed BASIC/ADDITIONAL key lists) — **PASS**.
6. `mvn clean verify` exits 0, 26 tests — **PASS** (verified independently).
7. Wrong-type test removal justified: typed registry keyed by `Class<T>` makes a wrong-type registration under `InfraPlanePerformanceModule.class` impossible — sound. All-or-nothing builder semantics preserved (tests still cover parse-failure and range-failure cases) — **PASS**.
8. `git diff --check` clean; style conforms (ProcessingResult<T> returns, validators, catch blocks, section comments, no streams/lambdas/Optional) — **PASS**.

## Findings

No blocking findings.

## Non-blocking observations

- `registerPerformanceModuleBuilder` returns `void` and swallows registration failure (logs WARNING/EXCEPTION but `loadEnvData()` still returns success). Core's `upsertRegisteredBuilder` returns boolean, but core treats builder registration as part of module building where failure is fatal; here registration is explicitly "convention/future-proofing" per the plan's documented `$ rb-modules` limitation, so non-fatal is a reasonable, plan-consistent choice.
- Local variable `INFRA_PLANE_PERFORMANCE_MODULE` in `build()` uses UPPER_SNAKE for a non-constant local; matches the module-identity naming used elsewhere in the diff (e.g., `INFRA_PLANE_PERFORMANCE_MODULE_KEY`) — cosmetic only.
- No `MongoDBModuleBuilder` added — correct per §10 rename-only decision; no false rebuild claims made.

## Follow-up

No further review pass required for this step. Proceed to rb-10.
