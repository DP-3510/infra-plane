# st-33 review — Universal single-place atomic write (C7)

- Step: st-33 — "Universal `place()`/`placeMany` single-write (perf F6 / concurrency F4 universal domain)"
- Stage: implementation review, round 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Universal_RepositoryImpl.java` — `git diff` (place() ~L281-312, placeMany catch ~L365-400, helpers `committedPrefixCount`/`allDuplicateKeyErrors` ~L810-860). Diff is layered with st-09 (ordered bulk, committed prefix) and st-13 (placeMany _id validation, replace/delete no-match honesty); st-33's slice is the `find().first()` removal + `DuplicateKeyException`→WARNING in `place()` and the `allDuplicateKeyErrors` WARNING branch in `placeMany()`.
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/repositories/UniversalPlaceAtomicRepositoryTest.java` — new file, 8 tests, read in full (540 lines).
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/repositories/UniversalBulkWriteRepositoryTest.java` — new/untracked file (st-09 artifact updated by st-33), read in full (550 lines).
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Services_RepositoryImpl.java:216-229` — st-08 precedent: `catch (DuplicateKeyException e) → WARNING "... already exists."`.
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/services/Universal_Service.java:183-228` — `place`/`placeMany` are pure pass-throughs returning the repository `ProcessingResult` unchanged; no message rewriting, no changes needed. Confirmed.
- Caller sweep: `grep` for `.place(`/`placeMany(` — all other callers go through entity services/controllers; `Universal_Controller` delegates to `universalService`. No other caller affected.
- Verification (evidence produced by THIS reviewer): ran `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='UniversalPlaceAtomicRepositoryTest,UniversalBulkWriteRepositoryTest' -DfailIfNoTests=false` — surefire reports `Tests run: 8, Failures: 0, Errors: 0` (UniversalPlaceAtomicRepositoryTest) and `Tests run: 6, Failures: 0, Errors: 0` (UniversalBulkWriteRepositoryTest). Compile of the whole module succeeded despite other in-flight steps.

## Findings

### Blocking

None.

### Checklist results

1. **place() truly atomic** — PASS. The `find(eq("_id", id)).first()` pre-check is gone; the single `insertOne` is the only write. `id` is hoisted before `try` (initialized `null`, assigned after validation) so the `catch (DuplicateKeyException)` can name it without re-reading a possibly-null document. The catch sits before the generic `catch (Exception)` and can only be triggered by `insertOne` inside this try — `getCollection`/validation cannot throw it. Verified by `placeHappyPathIssuesSingleInsertWithoutFind` asserting `findCalls == 0` and `insertCalls == 1`, and `placeDuplicateKeyReturnsWarning` asserting the stored doc is untouched.
2. **allDuplicateKeyErrors correctness** — PASS. `Universal_RepositoryImpl.java` helper: `null`/empty `getWriteErrors()` → `false` (stays EXCEPTION — cannot be reached by the WARNING branch since it requires all-dup over a non-empty list); any code outside {11000, 11001, 12582, 16460} → `false`; all-dup → `true`; internal exception → `false` (fail-safe toward EXCEPTION). Mixed dup/non-dup → EXCEPTION is the right conservative call: the committed prefix is still reported honestly in the message, and in ordered mode the driver surfaces the first error anyway, so a genuinely mixed list indicates something beyond a pure client `_id` conflict.
3. **Committed-prefix count** — PASS. `committedPrefixCount` infers the ordered-mode prefix from the first `BulkWriteError.getIndex()` (ops before the index committed; failing op and later ops unattempted), clamped to `[0, chunkSize]`, `-1` when no usable errors. Tests prove "processed 1 of 3" (all-dup, chunk 1), "processed 1 of 5" and "processed 3 of 5" (cross-chunk accumulation `processedCount + committedInChunk`) with exact document-state assertions (prefix landed, at/after-index docs absent, loop stops at failing chunk).
4. **WARNING vs EXCEPTION contract** — PASS. `place()` mirrors the st-08 entity-repo shape exactly (`Services_RepositoryImpl.java:227-228`: `catch (DuplicateKeyException) → WARNING "... already exists."`). `placeMany()` all-dup → WARNING "Duplicate key conflict ... — processed N of M"; mixed/non-dup and generic chunk failures stay EXCEPTION; the generic catch keeps the "failing chunk outcome is unknown" caveat. Consistent.
5. **Concurrency test** — PASS. `placeConcurrentRaceHasSingleWinner`: 8 threads, `ready`/`go` latches for a synchronized start, fake enforces unique `_id` via `ConcurrentHashMap.putIfAbsent` throwing the same `DuplicateKeyException` shape the driver raises for E11000. Asserts exactly 1 success, 7 WARNINGs, 1 stored doc, 0 find calls. Proves single-winner under the fake's atomic index; the real-server guarantee rests on the actual unique `_id` index, which is the documented Mongo contract — acceptable hermetic coverage.
6. **UniversalBulkWriteRepositoryTest expectations** — PASS. Natural-dup placeMany test now expects WARNING + "Duplicate key conflict" + "processed 1 of 5". The fake's scripted failure gained configurable `bulkFailCode` defaulting to **121** (DocumentValidationFailure, non-dup) — `placeManyScriptedMidChunkFailureCountsEarlierChunks` still asserts EXCEPTION "processed 3 of 5", so non-dup coverage is preserved, not weakened. The atomic test separately covers code 121 → EXCEPTION and generic `MongoException` → EXCEPTION unknown-outcome.
7. **Other callers** — PASS. `Universal_Service.place`/`placeMany` return repository results verbatim (lines 195, 220); interface signatures unchanged; no caller changes required or made.
8. **Style** — PASS. Step-tagged comments (`// st-33 ...`), `ProcessingResult.error(LogStatus.X, msg, cause)` discipline, exceptions converted at the repository boundary, no secrets, no new shared mutable state. Em-dash in messages matches the st-09 messages already in the file.

## Non-blocking observations

1. `place()`'s WARNING message ("Data to place by id [id] already exists.") fires for ANY `DuplicateKeyException` from `insertOne` — including a duplicate on a hypothetical non-`_id` unique index, where the message would misattribute the conflict to `_id`. Identical exposure exists in the st-08 entity repos; consistent precedent, not a regression.
2. In the `placeMany` `MongoBulkWriteException` catch, when `committedPrefixCount` returns `-1` (exception carries no usable write errors), the message reports "processed N of M" using only the fully-completed-chunk count without the "failing chunk outcome is unknown" caveat the generic `catch (Exception)` adds. This understates uncertainty in a rare edge; it is st-09 structure, not introduced by st-33, and the new WARNING branch is unreachable in that state (requires non-empty all-dup errors). Worth noting for a future honesty pass, not blocking.
3. Test count claim verified: 8 tests in the new suite (happy, dup-WARNING, repo-failure EXCEPTION, 8-thread race, all-dup prefix WARNING, code-121 EXCEPTION, generic EXCEPTION, placeMany happy) + 6 in the bulk suite — matches the implementer report.

## Verification evidence produced by this reviewer

- `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='UniversalPlaceAtomicRepositoryTest,UniversalBulkWriteRepositoryTest' -DfailIfNoTests=false` → surefire: 8/8 and 6/6 PASS, 0 failures/errors. Full module test-compile succeeded.

## Follow-up

No further review pass required for st-33. Wave-gate `mvn clean verify` remains the orchestrator's acceptance step per the step spec.
