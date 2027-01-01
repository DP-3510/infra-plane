# st-15a review — Batch fetch seam on entity repositories (P5 part 1)

- Step: st-15a (implementation, review round 1)
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- Spec: `plan/infra-audit-hardening/sections/step-decomposition.md` `### Step st-15a`; design `sections/remediation-design.md` §P5.
- Implementer report: `STATUS.md` st-15a IMPLEMENTED entry (incl. self-flagged `invalidatePerformanceCaches` follow-up).
- Diffs (working tree vs HEAD):
  - `repositories/interfaces/{Services,Configs,ServiceReports,Tokens}_RepositoryInt.java` — one `fetchByIds(List<String>)` each, documented contract.
  - `repositories/implementations/{Services,Configs,ServiceReports,Tokens}_RepositoryImpl.java` — `fetchByIds` + `toService`/`toConfig`/`toToken`/`toServiceReport` extraction + `volatile performanceConfig` / `performanceConfig()` / `resetPerformanceConfig()`.
  - `tools/BatchingSupport.java` (pre-existing helper, verified semantics).
  - `repositories/implementations/Universal_RepositoryImpl.java:130-229` (in-chunk precedent, read-only comparison).
  - Test fakes: `execution/Fake{Configs,Services,ServiceReports,Tokens}Repository.java`, `repositories/WriteTestFakes.java` (`filterIds`, `proxyFindIterable`).
  - New test: `repositories/EntityRepositoryBatchFetchTest.java` (7 tests).
- Commands run by reviewer:
  - `mvn -B -ntp -f infra-plane/pom.xml test -Dtest=EntityRepositoryBatchFetchTest` → **Tests run: 7, Failures: 0, Errors: 0 — BUILD SUCCESS** (reviewer-produced evidence).
  - Wave-gate `mvn clean verify` GREEN per orchestrator (reused, not re-run).

## Verification detail

1. **Chunking** — All four impls are byte-for-byte the same shape: `collection()` resolution → null/empty `ids` rejected `LogStatus.ERROR` before any `find` → `performanceConfig().getUniversalBatchSize()` → `BatchingSupport.chunkRanges(ids.size(), batchSize)` → per-range `ids.subList(range[0], range[1])` → one `find(in("_id", chunkIds)).into(new ArrayList<>())`. `chunkRanges` (`BatchingSupport.java:19-43`) produces `[start,end)` ranges of ≤ batchSize, rejects `batchSize <= 0`; matches the `Universal_RepositoryImpl.fetchManyById` precedent (`:209-222`) exactly, including resolving the collection before the ids check.
2. **`in()` filter construction** — `Filters.in("_id", chunkIds)` on the `_id` string field; `subList` views are read-only uses, safe. Missing ids are absent from the result (documented on the interface: "never an error") — st-15b can diff counts.
3. **Result ordering/dedup** — Mongo `$in` returns documents in arbitrary order; duplicate caller ids spanning chunks could yield duplicate models. Identical semantics to the Universal precedent; no ordering contract was specified. Acceptable.
4. **fetchById parity** — Verified against `git show HEAD:` for all four impls: the extracted `toConfig`/`toServiceReport`/`toToken`/`toService` bodies are character-identical to the deleted inline mappings (Services diff shows the same move). `fetchById` now delegates to the shared mapper; single-fetch behavior unchanged. The svc-1 field-equality assertion in the test additionally proves parity for the deepest mapping.
5. **Fake mirrors (repo rule)** — All four `*RepositoryInt` implementers in test scope carry `fetchByIds`: `FakeConfigsRepository:59`, `FakeServicesRepository:59`, `FakeServiceReportsRepository:59`, `FakeTokensRepository:90` (honors `throwingIds` escape / `failingIds` skip / `blockFetches` once per batch call). No other test doubles implement these interfaces (grep-verified). Impl `resetPerformanceConfig()` exists on all four.
6. **WriteTestFakes `filterIds`** — `filterIds` (`WriteTestFakes.java:446-473`) decodes `eq("_id", id)` → `BsonString` singleton and `in("_id", [...])` → `{"$in":[...]}` set; non-string values skipped. Semantics vs. the old `filterId` path are equivalent for every other filter shape: a Bson filter with no top-level `_id` or an undecodable `_id` clause still yields an empty snapshot (old code returned `idValue.toString()` garbage or null → also empty). `eq`/`in` are the only filter shapes any repository issues on `find` (`grep .find(` across impls: only `eq("_id",…)` and `in("_id",…)`; the generic `find(filter)` at `Universal_RepositoryImpl.java:862` is not exercised through `WriteTestFakes` — its tests use other fakes). No sibling breakage.
7. **Tests prove chunk counts** — `EntityRepositoryBatchFetchTest` registers `INFRA_PLANE_UNIVERSAL_BATCH_SIZE=2` and asserts exact `find` call counts (5 ids → 3 finds; 3 ids → 2; 5 ids → 3; single id → 1), missing-id absence, null/empty rejection with **zero** find calls on all four seams, and service model parity. Assertions on `countCalls("find")` precede the parity `fetchById` call, so the count is uncontaminated. Teardown restores `MongoDBModuleState` + `ModuleManager` + Saved* caches.
8. **performanceConfig caching/reset contract** — `private volatile InfraPlanePerformanceModule performanceConfig`, lazy `resolve()` on first use, `resetPerformanceConfig()` nulls the field — identical to `Universal_RepositoryImpl:1242-1258`. Consistent.
9. **Style** — `ProcessingResult`/`LogStatus` discipline, exception→`LogStatus.EXCEPTION` at the method boundary, repo comment style, no records/DI violations. Conforms.

## Findings

No blocking findings.

### Non-blocking observations

1. **`invalidatePerformanceCaches` gap — CONFIRMED, requires orchestrator follow-up.** `InfraPlaneBuildModulesCommand.invalidatePerformanceCaches` (`:87-142`) resets the four `Saved*` statics, `Universal_RepositoryImpl`, `Universal_Service`, and `MongoCollectionFactory` — but NOT the four entity `@Repository` impls, which now each cache `InfraPlanePerformanceModule` per bean instance. All five are Spring singletons in the same context; if entity beans survive a `[$ rb-modules]` rebuild the way the command's own comment implies beans can, a rebuilt `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` stays stale on them until context restart. The file is outside st-15a's declared touches, so this does not block — but the follow-up MUST be scheduled (natural home: a small step extending `invalidatePerformanceCaches` with `getBean` resets for the four impls + reset-hook test coverage, or folded into st-15b scope by orchestrator decision).
2. **`resetPerformanceConfig()` on the four entity impls is untested.** `PerformanceConfigResetTest` covers `Universal_RepositoryImpl` + `Saved*` only. The new public methods are one-line volatile-nulls identical to the tested pattern — acceptable for this step, but the follow-up in observation 1 should add coverage when wiring the resets.
3. **Fake/impl null-contract divergence (minor).** `Fake{Configs,Services,ServiceReports}Repository.fetchByIds` (and `FakeTokensRepository`) return `success` with an empty list for `ids == null`, while the impls reject null/empty with `LogStatus.ERROR`. The interface documents only the missing-id semantics, so this is not a contract violation, but a future test asserting rejection through a fake would diverge. Worth aligning fakes to reject null/empty in the follow-up or a later fake-fidelity pass.
4. **Duplicate-id caveat.** A caller passing the same id in two different chunks receives the model twice (per-chunk `$in` dedup only). Same as `Universal_RepositoryImpl.fetchManyById`; st-15b should dedup or document. Observation only.

## Recommendation

Approve st-15a. Schedule the `invalidatePerformanceCaches` entity-bean reset (observations 1–2) as an explicit follow-up step before or alongside st-15b — it is a correctness-of-knob-reload gap, not a blocker for the landed seam. No second review pass required for st-15a itself.
