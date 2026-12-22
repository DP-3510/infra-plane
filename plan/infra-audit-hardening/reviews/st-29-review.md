# st-29 review — GridFS concurrency hardening (C9/F6)

- Step: st-29 — "GridFS concurrency hardening (C9/F6 — fix now)"
- Stage: implementation, review round 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- Spec: `plan/infra-audit-hardening/sections/step-decomposition.md` `### Step st-29`; design `remediation-design.md` §C9 (lines 486-527).
- `git diff` / `git show HEAD:` on `Universal_Controller.java`, `Universal_RepositoryImpl.java`, `UniversalBinaryRepositoryTest.java`; new file `UniversalControllerBinaryTest.java` read in full.
- `MongoDBSetter.java:519-543` — confirms the real unique index `metadata_artifactId_unique` on `files.metadata.artifactId` the fake models.
- `Universal_RepositoryImpl.java:1057-1137` (placeBinaryArtifact) and `:1140-1185` (fetchBinaryArtifact) current source; `abortQuietly` at `:1328-1336`.
- Reviewer-ran verification: `mvn -B -ntp -q -f ./infra-plane/pom.xml test -Dtest='UniversalBinaryRepositoryTest,UniversalControllerBinaryTest'` → surefire reports `Tests run: 5, Failures: 0` (controller) and `Tests run: 8, Failures: 0` (repository) = 13/13 PASS. Live log output confirms the EXCEPTION event is emitted at `Universal_Controller.java:351` and the duplicate-key EXCEPTION at `Universal_RepositoryImpl.java:1134`.

## Acceptance criteria check

1. **Stream-open failure → error result before 200 commit** — MET. `openDownloadStream` already ran eagerly inside `fetchBinaryArtifact` pre-change (verified via `git show HEAD:`); the step documented the contract in-code. Repo test `downloadStreamOpenFailureReturnsErrorResult` scripts `openDownloadStream` failure → EXCEPTION result, no stream handed out. Controller test `fetchBinaryStreamOpenFailureReturnsErrorBeforeCommit` proves EXCEPTION result → 500 JSON envelope, never a `StreamingResponseBody`.
2. **Mid-stream failure logged EXCEPTION** — MET. `Universal_Controller.fetchBinary` `StreamingResponseBody` now catches `IOException | RuntimeException` around `transferTo`, emits `ProcessingResult.error(LogStatus.EXCEPTION, …, e)` (verified live in test output as the codebase's logging call) and rethrows so the container aborts rather than reporting clean EOF. Try-with-resources still closes the caller-owned stream; `fetchBinaryMidStreamFailurePropagatesAndCloses` proves propagation + close.
3. **Concurrent-overwrite test: loser aborts cleanly via unique index** — MET. `concurrentOverwriteLoserAbortsCleanlyViaUniqueIndex` forces real overlap via `CyclicBarrier(2)` inside `openUploadStream`; exactly one success + one EXCEPTION, `committedUploads` delta +1, `duplicateRejections >= 1`, `abortedUploads >= 1`, survivor carries a winner payload.
4. **`mvn clean verify` green** — deferred to wave-gate per pipeline convention; focused suites verified green by reviewer (13/13).
5. **Residual documented** — MET in code comments (repo impl eager-open block + controller catch comment); docs deferred to st-26 per spec.

## Findings

No blocking findings.

### Non-blocking observations

1. The "eager stream resolution" deliverable is documentation-only — `bucket.openDownloadStream(file.getId())` already executed inside `fetchBinaryArtifact` before this step (confirmed against `HEAD`). The spec's fix-shape item assumed it was lazy; the implementer verified the pre-existing behavior and pinned it with an accurate comment plus tests. Honest and correct; no code change was needed.
2. `Universal_Service.java` needed no st-29 change (pure pass-through for binary fetch/place); the service diff in the worktree belongs to other steps (namespace validation, management-write gate). No scope creep into st-29's diff.
3. ScriptedGridFS fidelity is good: unique `artifactId` arbitration via `artifactIndex` map + `synchronized` commit mirrors `metadata_artifactId_unique`; `DuplicateKeyException` carries the real driver's error shape (code 11000 BsonDocument, ServerAddress, WriteConcernResult). Barrier await is bounded (30s) so a broken test fails rather than hangs. Minor simplification: the fake buffers the whole upload until `close()` whereas the real driver streams chunks during `write()` — immaterial since arbitration happens at file-doc insert on close.
4. Cosmetic: `UniversalBinaryRepositoryTest` uses fully-qualified `java.util.Arrays.equals` in one assert while `assertArrayEquals` is already imported — style nit only.
5. The controller stream-open-failure test scripts the service return rather than driving the real chain; acceptable and documented in the test header — the real chain is covered by the repository-level ScriptedGridFS test.

## Another review pass required?

No — APPROVED as-is.
