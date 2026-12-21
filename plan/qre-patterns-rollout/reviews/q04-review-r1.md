# Review — q04-bounded-ops (r1)

- Step: q04-bounded-ops
- Stage: implementation
- Review round: r1
- Date: 2026-12-13
- Verdict: **APPROVED**

## Evidence inspected

- `plan/qre-patterns-rollout/PLAN.md` step q04 (~line 272) and `sections/02-bounded-remote-operations.md` **in full** (§3.1 chunkRanges contract, §3.2 per-op merge table, §3.3 cached-resolve spec, §6 acceptance evidence).
- `STATUS.md` implementer report for q04.
- New file read in full: `infra-plane/src/main/java/io/github/dp3510/infra_plane/tools/BatchingSupport.java`.
- Full read of `infra-plane/.../repositories/implementations/Universal_RepositoryImpl.java` (post-q09 line numbers; q04 content verified intact after q09's concurrent fetchAll removal).
- `git show HEAD:.../Universal_RepositoryImpl.java` — pre-change source of all 5 ops for per-op semantic comparison.
- `InfraPlanePerformanceConfigurations.java` read in full (resolve() contract, defaults, builder range guard cross-checked via q03 review).
- `git diff` on `Universal_RepositoryInt.java` — only change is the `fetchAll` declaration removal, which is **q09's** in-flight/approved work, not q04; all 5 chunked signatures untouched.
- Reviewer-produced verification: `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS** (5.4s, 70 source files, TestInfrastructureSmokeTest 2/2 green). First attempt failed on q09's half-applied fetchAll removal (controllers calling deleted service methods); retried after q09 completed — green. Failure was entirely outside q04's touch domain.
- Reviewer-run greps on `Universal_RepositoryImpl.java`: `chunkRanges` → exactly 5 call sites; `ordered(false)` → 2 hits (per-chunk placeMany/replaceManyById); no `insertMany`/`ordered(true)`; `resolve()` → single hit inside `performanceConfig()` accessor only.

## Acceptance criteria

| Criterion | Result |
|---|---|
| `Universal_RepositoryInt` unchanged by THIS step; 5 chunked signatures untouched | PASS — interface diff contains only q09's `fetchAll` removal; the 5 many-op signatures are byte-identical to HEAD |
| exactly 5 `chunkRanges` call sites | PASS — one per op (checkExistanceManyById, fetchManyById, placeMany, replaceManyById, removeManyById) |
| `ordered(false)` preserved per chunk; no `insertMany`/`ordered(true)` | PASS — `bulkWrite(operations, new BulkWriteOptions().ordered(false))` inside each chunk loop for both write ops |
| every `chunkRanges` result handled via `getSuccess()` before `getData()` | PASS — all 5 sites use the §3.1 two-line pattern `if (!rangesResult.getSuccess()) return ProcessingResult.error(rangesResult.getLog());` |
| `resolve()` only inside cached `performanceConfig()` accessor | PASS — `private volatile InfraPlanePerformanceConfigurations performanceConfig` field (:33); `resolve()` called once at :372 inside the accessor; hot paths call `performanceConfig().getUniversalBatchSize()` |
| OQ-8 return-correctness (§3.2 checklist) | PASS — see per-op table below |
| `fetchAll` untouched by this step | PASS — impl `fetchAll` was unmodified at q04 implementation time (implementer evidence + diff); its subsequent removal is q09 scope, already APPROVED r1 |
| `mvn -B -ntp -f infra-plane/pom.xml clean verify` green | PASS — reviewer re-ran, BUILD SUCCESS (after q09's concurrent edits settled) |

## Per-op semantic verification vs `git show HEAD:` (OQ-8 checklist)

| Op | Pre-change behavior | Post-change | Verdict |
|---|---|---|---|
| `checkExistanceManyById` | pre-fill `HashMap` `false` for all ids → single `find(in("_id", ids))` → `data.put(id, true)` per found doc → same success message | identical pre-fill, then per-chunk `find(in("_id", chunkIds))` with `subList` views; `true` sets accumulate across chunks into the same map; same message/payload | PASS — same result contract; per-chunk `find` calls are the same driver call §3.2 prescribes |
| `fetchManyById` | single `find(in(...)).into(new ArrayList<>())` → `List<Document>` payload | `documents.addAll(chunkDocuments)` per chunk in chunk order; ordering class = per-chunk driver order, explicitly sanctioned by §3.2 merge table | PASS |
| `placeMany` | build `InsertOneModel` list over all bodies → one `bulkWrite(..., ordered(false))`, result ignored → static message | per-chunk model list → per-chunk `bulkWrite(..., ordered(false))`, result ignored; same static message; no ordering guarantee introduced | PASS — OQ-8 partial-failure delta is the approved residual |
| `replaceManyById` | **validate `_id` for ALL bodies upfront** (loop before any write) → build `ReplaceOneModel`s → one `bulkWrite ordered(false)` | validation loop (:291-294 area) still runs over the **entire** `bodies` list **before** `chunkRanges` and before any chunk write — a late invalid `_id` cannot leave earlier chunks committed; per-chunk `ReplaceOneModel` bulkWrite ordered(false) | PASS — the critical safety property is preserved |
| `removeManyById` | single `deleteMany(in("_id", ids))` → message `"Successfully removed many data by id, [<deletedCount>]."` | per-chunk `deleteMany`, `deletedCount += result.getDeletedCount()` (long) → identical message shape with summed total | PASS |

Error paths: all 5 ops keep the same outer try/catch → `ProcessingResult.error(LogStatus.EXCEPTION, ...)` envelopes with unchanged messages; `chunkRanges` failure propagates via `ProcessingResult.error(rangesResult.getLog())` before any Mongo call. A mid-list chunk failure skips remaining chunks — the recorded, user-approved OQ-8 residual; envelope outcome (error) is identical.

`batchSize <= 0` cannot reach `chunkRanges` in practice (builder rejects `<= 0` → all-defaults fallback, default 1000 — q03 verified), and `chunkRanges` itself guards `batchSize <= 0`/`size < 0` → error, so no division/loop hazard exists regardless.

## DP-3510 style

- `BatchingSupport`: `public final class`, private ctor, static `ProcessingResult<List<int[]>> chunkRanges(int size, int batchSize)` with one-param-per-line signature, try/catch body, `// CONSTRUCTORS`/`//TOOLS` sections, import header comment sections (`// java`, `// mvn`, `// core`, `// own` — empty sections present), no streams/lambdas/enhanced-for/`var`. Compliant.
- Repo impl: `// VARIABLES` volatile field, `// OTHER` accessor at file end, index loops, `this.` accessors, catch-on-new-line. The `performanceConfig()` accessor matches §3.3 spec verbatim (instance `volatile` variant for the repository, per spec).
- Pre-existing typos in untouched messages (`doesn`t`, `it`s`, `collecton`, `Varaible`) are preserved identifiers/messages — correct per "keep existing identifiers as they are".

## Findings

None blocking.

## Non-blocking observations

1. `performanceConfig()`'s catch returns `new InfraPlanePerformanceConfigurations()` **without caching** — if `resolve()` ever threw persistently, every request would retry it (the log-spam scenario the cache exists to prevent). In practice `resolve()` never throws (it catches internally and returns defaults), so this is a dead defensive path; harmless.
2. `performanceConfig` is an instance field on the `@Repository` singleton — benign-race-on-first-use per §3.3; `resolve()` is side-effect-free. Compliant.
3. Review ran concurrently with q09's fetchAll-removal edits to the same file; q04 hunks were re-verified intact post-q09 (line numbers shifted ~+17→current). First `mvn verify` attempt failed solely on q09's mid-edit state; second attempt green. No action needed — recorded for the evidence log's honesty.
4. `checkExistanceManyById` pre-fills the `false` map before `chunkRanges`; on a `chunkRanges` error the map is discarded with the error result — same observable contract as any pre-write validation failure.

## Another review pass required?

No — APPROVED as-is.
