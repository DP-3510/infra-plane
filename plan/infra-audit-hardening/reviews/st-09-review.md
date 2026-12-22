# st-09 review — Ordered bulk writes + committed-count error reporting (C5)

- Step: st-09 (implementation)
- Review round: 2 (re-verification against the st-13/st-33-layered working tree)
- Date: 2026-12-22
- Verdict: **APPROVED**

Round 1 (below, preserved) approved the step when the diff was st-09-only.
Round 2 re-inspected the CURRENT diff: `Universal_RepositoryImpl.java` has
since been layered by st-13 (namespace/_id validation, no-match honesty) and
st-33 (all-duplicate-key → WARNING, atomic place). st-09's ordered-bulk and
committed-count semantics were re-verified in place and still hold; the
layered changes only ADD pre-validation and reclassify one error branch —
they do not weaken st-09's contract.

## Evidence inspected (round 2 — produced by this reviewer)

- `git diff` of `infra-plane/.../repositories/implementations/Universal_RepositoryImpl.java`:
  - `placeMany` bulkWrite at ~`:365` issues `new BulkWriteOptions().ordered(true)`;
    chunk loop `return`s on `MongoBulkWriteException` or generic `Exception`
    so later chunks are never attempted.
  - `replaceManyById` bulkWrite at ~`:485` identical pattern; pre-loop `_id`
    validation (`:457-461`) guarantees 1 doc = 1 op, so
    `processedCount += chunkBodies.size()` is exact.
  - `committedPrefixCount` (`:815-831`) and `allDuplicateKeyErrors`
    (`:833-855`) are stateless private helpers — no shared mutable state.
  - `removeManyById` (`:783-800`) tracks `processedIds` of completed chunks
    and reports `"the failing chunk outcome is unknown"` on failure.
- `git diff` of `services/Universal_Service.java`: all changes are st-13
  namespace/ids-cap validation — no st-09 error-message pass-through was
  needed (bulk results already flow through `ProcessingResult` unchanged).
- Test `repositories/UniversalBulkWriteRepositoryTest.java` (550 lines, 6
  `@Test`): pins `ordered=true` on every recorded `BulkWriteOptions`,
  dup-key partial commit, scripted mid-chunk failure counting earlier
  chunks ("processed 3 of 5"), replace prefix ("processed 1 of 5"),
  deleteMany processed-ids + unknown-outcome caveat, and multi-chunk
  success paths.
- Commands run by this reviewer:
  - `mvn -B -ntp -f infra-plane/pom.xml test-compile` — FAILS, but ONLY on
    `test/.../security/SecurityControllerManagementWriteTest.java`
    (varargs/List mismatch — in-flight non-st-09 work). Zero errors in any
    st-09 file; main sources compiled clean (`target/classes` fresh).
  - Fallback per orchestrator instruction: javac + JUnit 6.1.3 launcher —
    `UniversalBulkWriteRepositoryTest`: **6/6 tests PASS** against the
    freshly compiled classes.

## Acceptance-criteria verification (round 2)

1. **Ordered semantics** — `ordered(true)` on both bulkWrite paths; failure
   returns immediately, no reorder (ops built in input order), later chunks
   never attempted. `removeManyById` chunks are sequential single commands;
   a failure aborts the loop. ✓
2. **Committed-count honesty** — `processedCount`/`processedIds` accumulate
   only fully completed chunks; in-chunk prefix = clamped
   `getWriteErrors().get(0).getIndex()` (driver 5.13 reports no committed
   count — r1 javap-verified); `-1` fallback reports completed chunks only.
   Message always states `"processed N of M ... before failure"` — never
   overstates, never false success. The st-33 all-dup branch still carries
   the same committed-total in its WARNING message. ✓
3. **Error paths** — `MongoBulkWriteException` → WARNING (all-dup, st-33)
   or EXCEPTION; generic `Exception` → EXCEPTION with explicit
   unknown-outcome caveat; `ProcessingResult.error` overloads unchanged;
   no signature/interface changes. ✓
4. **Concurrency** — all counters are method locals; helpers are pure;
   nothing shared or mutable added. ✓
5. **Tests** — cover ordered-vs-failure on all three bulk paths, partial
   commit counts, cross-chunk accumulation, and success paths; fake
   reproduces ordered partial-commit shape (r1 verified ctor fidelity).
   Reviewer-ran: 6/6 PASS. ✓
6. **Style** — comments document the driver limitation and honesty
   rationale; naming/formatting consistent; English clean. ✓

## Findings (round 2)

None blocking.

## Non-blocking observations

1. `UniversalBulkWriteRepositoryTest.replaceManyByIdReportsCommittedPrefix`
   javadoc says "op index 2 ... reports 2 of 5" but the code sets
   `bulkFailOpIndex = 1` and asserts "processed 1 of 5" — stale comment
   only; assertions and behavior are correct.
2. Carried from r1: `committedPrefixCount` uses `get(0)` rather than min
   index (safe in ordered mode); `> chunkSize` clamp is unreachable with a
   conforming driver; write-concern-error-with-empty-writeErrors understates
   the committed count — conservative direction only.
3. The `mvn test-compile` failure is `SecurityControllerManagementWriteTest`
   (in-flight non-st-09 work) — orchestrator should ensure that step fixes
   or scopes it before the wave-gate.

## Recommendation

Approve (round 2). No further review pass required for st-09.
