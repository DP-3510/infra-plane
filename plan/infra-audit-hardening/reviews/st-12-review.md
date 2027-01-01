# st-12 review — Request-size caps on universal `*-many` endpoints (S5 enforcement) + reset-wiring follow-up

- Step: st-12 (implementation + follow-up fix)
- Stage: implementation
- Review round: 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/services/Universal_Service.java` (full diff + full file method inventory)
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/services/UniversalServiceRequestCapsTest.java` (new, 340 lines, 8 tests)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/modules/InfraPlaneBuildModulesCommand.java` (diff: `invalidatePerformanceCaches`)
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/commands/modules/InfraPlaneBuildModulesCommandTest.java` (diff: +2 reset tests, `performanceModule`/`fakeContext`/`defaultValue` helpers)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/InfraPlanePerformanceModule.java` (ctor order, getters, `resolve()` contract)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/builders/env/modules/InfraPlanePerformanceModuleBuilder.java` (knob parsing + `>= 1` range checks, defaults 10000/1000/64)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Universal_RepositoryImpl.java:1241-1261` (identical lazy-resolve/reset contract)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/Universal_Controller.java` (every list endpoint routes through the capped service methods)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/setters/MongoDBSetter.java:237-245` (`MongoCollectionFactory` is a real `@Bean`, so `getBean` resolution is valid)
- Plan artifacts: `sections/step-decomposition.md` st-12 entry, `sections/remediation-design.md` §S5/§P3
- Reviewer-run verification: `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='UniversalServiceRequestCapsTest,InfraPlaneBuildModulesCommandTest'` → **BUILD SUCCESS**, `Tests run: 13, Failures: 0, Errors: 0` (caps 8/8, build-modules 5/5). Wave-gate `mvn clean verify` reported green by orchestrator after st-15a.

## Acceptance-criteria check

- **Caps on ALL `*-many` paths** — verified by full method inventory of `Universal_Service` and the controller call graph:
  - `checkExistanceManyById` (ids), `fetchManyById` (ids), `removeManyById` (ids) → `INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST`
  - `placeMany`, `replaceManyById` → `INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST`
  - `createCollection` `indexSpecs` (populated from `CreateCollectionRequest.getIndexes()` at `Universal_Controller.java:244`) → `INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES`
  - No `*-many` path missed. `fetchIdsByTimeRange`/`fetchDocsByTimeRange` are paged scan endpoints bounded by the st-09/st-07 scan-page-size knob, not unbounded lists — correctly out of scope. All other endpoints are single-document.
- **Rejection is honest WARNING naming the knob** — `sizeCapViolation` emits `ProcessingResult.error(LogStatus.WARNING, "Request rejected: [<var>] size [N] exceeds the configured cap <ENV_KEY> [M]; split the request into smaller batches.")`. Tests assert `LogStatus.WARNING` and knob-name presence for all three caps.
- **Rejection before repository** — cap check sits inside the permission-granted branch, before `universalRepository.*`; `CountingRepository` fake counters prove zero invocations on over-cap. Denied caller still gets `LogStatus.SECURITY` first (tested).
- **Null/empty delegation** — `null` maps to size 0 (`<= max`) and delegates to the repository which owns null/empty validation; tested for `fetchManyById(null)`. Empty list likewise delegates.
- **Caps cannot be bypassed** — every list-accepting controller endpoint funnels through the capped service methods; there is no alternate entry into `Universal_RepositoryImpl`'s many-methods from the REST surface. Knobs are `>= 1` range-checked in the builder (`InfraPlanePerformanceModuleBuilder.java:125-140`), so a misconfigured env falls back to safe defaults rather than disabling the cap.
- **Boundary semantics** — `size <= max` passes (cap = maximum allowed), matching "reject when size exceeds cap". At-cap and cap+1 both tested on all six endpoints.
- **Module resolution contract** — `performanceConfig()` is byte-for-byte the `Universal_RepositoryImpl` contract: volatile field, lazy `InfraPlanePerformanceModule.resolve()`, fallback `new InfraPlanePerformanceModule()` on exception. `resolve()` itself never returns null (defaults on missing module), so the cache cannot pin a null. Thread-safe under concurrency (benign double-resolve).
- **Reset wiring (follow-up)** — `invalidatePerformanceCaches` now resets `Saved*` statics, then per-bean best-effort resets with no skip paths: repository WARNING no longer early-returns; `Universal_Service` reset is placed **before** the `MongoCollectionFactory` block whose missing-bean branch `return`s — correct placement per the assignment. `invalidatePerformanceCaches` runs on every rebuild attempt before the `rebuildResult` check (`InfraPlaneBuildModulesCommand.java:52`), and `MongoCollectionFactory` is a genuine `@Bean` (`MongoDBSetter.java:237`) so `getBean` can resolve it. Both new tests use a `Proxy`-based `ConfigurableApplicationContext` fake and deliberately leave the repository bean absent to prove the WARNING path does not skip the other resets.
- **Style** — matches repo conventions: section markers (`// OTHER`), comment style, brace/indentation, generic `<T> ProcessingResult<T>` helpers, honest WARNINGs. No secrets, no exceptions escaping internals (cap path is pure size arithmetic).

## Findings

None blocking.

## Non-blocking observations

1. `performanceConfig()`'s catch block returns a fresh `InfraPlanePerformanceModule()` without caching — identical to the repository impl, so consistent; only reachable if `resolve()` itself throws, which it already guards internally. No action needed.
2. `UniversalServiceRequestCapsTest` uses sweep-interval `1000L` in its module ctor while `InfraPlaneBuildModulesCommandTest.performanceModule` uses `0L`; both are correct for their purposes (the caps test never touches `Saved*` caches). Cosmetic only.
3. The `st-15a` STATUS note flags a parallel follow-up (entity-repository `performanceConfig` resets in `invalidatePerformanceCaches`) owned by a future step — not st-12 scope; orchestrator already tracks it.

## Re-review required?

No — verdict is final for this round.
