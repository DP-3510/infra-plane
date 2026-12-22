# st-08 review r2 — Honest atomic writes in the four entity repositories (C4)

- Step: st-08 (implementation stage), review round 2
- Date: 2026-12-22
- Verdict: **APPROVED**
- Context: round 1 already APPROVED this step (see STATUS evidence log). This
  round re-verifies the st-08 contract against the CURRENT layered diff —
  st-14 (evict-before-write + post-commit evict, r2-approved) and st-15a
  (chunked `fetchByIds`) landed on the same four files afterwards.

## Evidence inspected (reviewer-produced)

- `git diff` of `repositories/implementations/{Configs,Services,Tokens,ServiceReports}_RepositoryImpl.java`
  — write paths re-inspected post-layering.
- `git diff` of `src/test/.../repositories/WriteTestFakes.java` — fake
  `DuplicateKeyException` (real 5.13.0 ctor, code 11000/`DuplicateKey`),
  acknowledged `UpdateResult`/`DeleteResult` with honest matched/deleted
  counts; st-14 `gateWrite`/`writeHook`/`scriptedFailures` seams are additive
  and do not alter st-08 semantics.
- `EntityRepositoryWriteHonestyTest.java` — 16 `@Test` methods, all four
  outcomes covered per repo (place-happy/dup→WARNING, replace-happy/missing→WARNING,
  remove-happy/missing→WARNING), each asserting `countCalls("find") == 0` on
  write paths.
- `remediation-design.md` §C4, `step-decomposition.md` `### Step st-08`.
- Reviewer-ran verification: `mvn compile` clean; `mvn test` blocked by
  unrelated in-flight `UniversalBinaryRepositoryTest`/`ScriptedGridFS`
  compile error (non-st-08) → fallback javac + JUnit 6.1.3 launcher:
  **EntityRepositoryWriteHonestyTest 16/16 PASS**.

## Acceptance criteria check (re-verified on layered diff)

1. **unit tests cover all four outcomes per repo** — satisfied: 16 tests,
   fakes per WriteTestFakes pattern; reviewer-ran 16/16 PASS.
2. **no `find().first()` existence pre-check in entity-repo write paths** —
   satisfied: grep-verified; remaining `find()` calls are read paths only
   (`checkExistanceById` ~:58, `fetchById` ~:80, chunked `fetchByIds` ~:120).
3. **`mvn clean verify` green** — wave-gate green per orchestrator reports;
   reviewer produced targeted javac+JUnit evidence (16/16) since full
   `mvn test` is currently red on an unrelated in-flight step.

## Correctness re-verification

- All four impls are structurally identical: `insertOne` is the atomic
  place guard; `catch (DuplicateKeyException)` precedes the generic
  `catch (Exception)` → WARNING "already exists". `Saved*.update` only on
  successful insert — cache not polluted on the duplicate path.
- `replaceById`: `UpdateResult.getMatchedCount() == 0` → WARNING;
  `matchedCount` (not `modifiedCount`) correctly avoids false WARNING on
  identical replacements. st-14's pre/post `Saved*.delete` pair runs before
  the count check on every non-exception outcome — consistent with the
  st-14 r2 approval (0-match means no committed doc; cache eviction is
  correct).
- `removeById`: `DeleteResult.getDeletedCount() == 0` → WARNING; same
  st-14 layering, same reasoning.
- Tokens `replaceById` false-failure fix intact:
  `ProcessingResult.success(LogStatus.INFO, ...)` (was `error(INFO)`).
- No upsert semantics introduced; null/empty ids still guarded; exceptions
  funnel to `ProcessingResult.error(EXCEPTION, ..., e)` at the repository
  boundary per protocol.
- st-33 consistency: entity `place` now mirrors `Universal_RepositoryImpl.place`
  (insertOne + DuplicateKeyException→WARNING, zero find calls) — precedent
  upheld.

## Findings

No blocking findings.

## Non-blocking observations

1. `mvn test-compile` currently fails on unrelated in-flight
   `UniversalBinaryRepositoryTest` (`ScriptedGridFS` unresolved) — not
   st-08 scope; targeted javac+JUnit evidence stands in.
2. Entity-repo place has no dedicated concurrent-race test (unlike st-33's
   8-thread universal race). Spec acceptance does not require it; the
   atomicity argument rests on the unique `_id` index + DuplicateKeyException
   mapping, which the fake now models faithfully. Awareness only.
3. Pre-existing message typos ("alredy exist", "doesn`t exist") preserved —
   consistent with r1 observation; log-string BC.

## Follow-up

No further review pass required for st-08.
