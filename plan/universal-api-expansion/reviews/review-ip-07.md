# Review — ip-07 (Repository scan tests)

- Step: ip-07 — Coverage for fetchIdsByTimeRange/fetchDocsByTimeRange repo paths
- Stage: tests → review
- Review round: 1
- Date: 2026-12-21
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/test/java/io/github/dp3510/infra_plane/repositories/UniversalScanRepositoryTest.java`
  (full file, 727 lines, 29 `@Test` methods) — read end to end.
- Production under test: `Universal_RepositoryImpl.java` lines 216-258 (public
  wrappers), 453-573 (`scanByTimeRange`), 583-605 (`ensureScanIndex`),
  611-630 (`extractTimeUs`); `UniversalScanCursor.java` (codec);
  `TimeRangeScanRequest.java` (ctor/getters).
- Fakes: `RepositoryTestFakes.java` API surface (grep-verified:
  `setFindResults`, `setIndexCreationFailure`, `setScriptedResult`,
  `clearRecordings`, `getFindCalls`/`RecordedFindCall.getMethod|getArgument|
  getArgumentJson`, `getIndexSpecs`/`RecordedIndexSpec.getDataBaseName|
  getCollectionName|getIndexKeys`).
- Contract: `sections/api-and-security.md` §3-§6, §9; `PLAN.md` step ip-07;
  prior verdicts `review-ip-03.md`, `review-ip-06.md`.
- Core semantics: `ProcessingResult.java` (`error(String)` → always
  `LogStatus.ERROR`, lines 195-197; ctor emits the log event with the true
  status, line 130) — evidence for the flagged observation.
- Repo idiom evidence: `grep 'ProcessingResult.error(.*getLog())'` → ~30 sites
  across `Universal_RepositoryImpl` (lines 96,119,133,166,189,196,227,266,
  294,301,333,359,371,405,426,433,469,506,511,562), `ServiceReports_
  RepositoryImpl`, `Tokens_RepositoryImpl`, `AuthHashSupport`.
- `git status`/`git log`: branch `main-dev`, HEAD `30714e9` unchanged — no
  commits; the step's only file is the new untracked test class. Other dirty
  files belong to approved earlier steps; `src/test/.../services/
  UniversalServiceScanTest.java` is in-flight ip-08 work, not this step.
- Reviewer-run verification (own evidence):
  1. `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='UniversalScanRepositoryTest'`
     → **BUILD SUCCESS, Tests run: 29, Failures: 0, Errors: 0**.
  2. `mvn -B -ntp -f infra-plane/pom.xml test` → **BUILD SUCCESS,
     Tests run: 270, Failures: 0, Errors: 0, Skipped: 0** (227 baseline +
     29 ip-07 + 14 ip-08 `UniversalServiceScanTest` landing concurrently —
     the delta over the implementer's claimed 256 is ip-08, not ip-07).

## Acceptance-criteria verification

| Criterion | Result |
|---|---|
| every branch of the scan core has a test | PASS (see branch map below; one residual non-blocking observation) |
| `ensuredScanIndexes` concurrency test + failure-not-cached retry | PASS — real race, pinned semantic asserted |
| `-Dtest='UniversalScanRepositoryTest'` green | PASS — reviewer ran it: 29/29 |

### Branch map (scanByTimeRange + wrappers vs tests)

- factory failure → `error(getLog())`: `factoryErrorResultPropagatesThroughTheScan`
- null request (both variants): `nullRequestReturnsErrorResult`
- null/empty `timeField`: `nullOrEmptyTimeFieldReturnsErrorResult`
- invalid `timeField` — `_id`, `a..b`, `.leading`, `trailing.`, space, `$`,
  `-`: `invalidTimeFieldPathsReturnErrorResult` (7 cases, ERROR asserted)
- boxed-Long absent `fromInclusive`/`toExclusive` vs explicit `0` accepted:
  `missingRangeBoundsReturnErrorResult`, `explicitZeroBoundsAreAccepted`
- `from > to` ERROR / `from == to` empty page: `fromGreaterThanToReturnsErrorResult`,
  `equalBoundsYieldAnEmptyPageNotAnError`
- `limit < 1` (0, −5): `limitBelowOneReturnsErrorResult`; absent limit → knob
  (registered module knob 3 → driver limit 4): `absentLimitUsesTheConfiguredScanPageSize`;
  `> 10000` clamp (20000 → driver limit 10001): `limitAboveTheCeilingIsClampedTo10000`;
  defensive `pageSize < 1` via hand-built knob 0: `unusableConfiguredPageSizeReturnsErrorResult`
- malformed cursor (bad Base64-url AND valid Base64-url without `:`):
  `malformedCursorReturnsErrorResult`; empty cursor = first page, no `$or` in
  filter: `emptyCursorBehavesAsTheFirstPage`
- query shape: `and(gte,lt)` bounds asserted structurally via Bson→Document
  (not string matching), compound sort `{timeField:1,_id:1}`, `limit=pageSize+1`,
  ids projection `{timeField:1}` (`_id` implicit), docs variant NO projection
  call (`assertNull` on the recorded `projection` arg — non-vacuous, the call
  genuinely never happens): `scanQueryShapeMatchesTheContract`
- cursor resume `$or`/`$gt`/`_id` predicate with encoded time+id present:
  `cursorResumePredicateIsAddedToTheFilter`
- paging: pageSize 2 + 3 scripted docs → 2 ids, `hasMore`, cursor decodes to
  LAST RETURNED `(200,"id-b")` not probe `(300,"id-c")`;
  `lastPageHasMoreFalseAndNullCursor`; `idsVariantMapsDocumentIdsIntoAStringList`;
  `docsVariantReturnsTheScannedDocuments`; `emptyPageReturnsASuccessWithAnEmptyList` (INFO)
- dotted `timeField` `meta.ts` resolves nested value into cursor;
  non-numeric terminal value and missing `_id` on last returned doc → ERROR:
  `dottedTimeFieldResolvesTheNestedValueForTheCursor`,
  `nonNumericTimeValueOnTheLastReturnedDocumentReturnsError`,
  `missingIdOnTheLastReturnedDocumentReturnsError`
- index ensure once per (db,col,timeField) — repeat no re-create, different
  timeField and different collection DO re-create; compound spec
  `{timeField:1,_id:1}` with db/collection attribution:
  `indexIsEnsuredOncePerDatabaseCollectionAndTimeField`,
  `ensuredIndexSpecIsTheCompoundTimeFieldThenIdIndex`
- `createIndex` failure → failed result + NEVER cached (cleared failure →
  retry succeeds; third call hits cache; exactly 2 recorded specs):
  `createIndexFailureIsReportedAndNeverCached`
- MANDATORY concurrency: `concurrentFirstScansProduceCorrectResultsWithBenignDuplicateEnsures`
  — 8 threads gated on `CountDownLatch(1)`, results via `AtomicReferenceArray`,
  per-thread `Throwable[]` + `join(30s)` + `isAlive` assert; every thread must
  succeed with identical correct ids/`hasMore=false`; ensure attempts pinned
  `1..8` (at-least-once, benign duplicates allowed per §6). Real race, correct
  assertions, deterministic bounds — not timing-flaky.
- exception discipline: throwing factory → docs variant returns EXCEPTION
  verbatim (asserted); ids variant re-wraps to ERROR (asserted `!success`,
  status deliberately unpinned with explanatory comment):
  `throwingFactoryBecomesAnExceptionResultNeverAThrownException`

Assertions are real throughout: structural BSON assertions, decoded-cursor
round-trips, exact id lists, recorded-call argument inspection, and recorded
index-spec counts — no vacuous `assertTrue(true)` patterns.

## Flagged observation — `ProcessingResult.error(x.getLog())` status downgrade

**Judged: ACCEPTABLE — established repo idiom, not a defect. No ip-03 fix
required.**

Facts verified independently:

- `ProcessingResult.error(String)` (`ProcessingResult.java:195-197`) always
  produces `LogStatus.ERROR`; `getLog()` returns a `String`, so
  `error(x.getLog())` binds to that overload and discards the inner status.
  Core exposes NO status-preserving propagate overload.
- The idiom is universal in this repo: ~30 call sites including every
  pre-existing method of `Universal_RepositoryImpl` itself (e.g. line 96,
  119, 133 for `collectionResult`/`rangesResult` propagation) and
  `AuthHashSupport`. ip-03's line 227 (`fetchIdsByTimeRange` re-wrap) and
  lines 469/506/511/562 (`scanByTimeRange` propagations) follow it exactly.
- The inner failure is NOT silenced: `ProcessingResult`'s constructor emits
  the log event with the TRUE status at creation time (`emitLogEvent`,
  line 130) — the EXCEPTION is still logged as EXCEPTION; only the returned
  envelope's `logStatus` field reads ERROR. Consumers see `success=false`
  plus the full message either way.
- Contract §9's table assigns statuses "where" conditions are detected
  (repo validation/catch-all); the propagation envelope downgrade is
  pre-existing repo-wide transport behavior identical for all 12 existing
  universal ops — ip-07 neither introduced nor worsened it, and ip-03 (which
  owns that code) was already APPROVED with it.
- The tests handle it honestly: `createIndexFailureIsReportedAndNeverCached`
  asserts the message content without pinning the downgraded status (comment
  explains why); `throwingFactory...` pins EXCEPTION on the docs variant and
  only `!success` on the ids variant with the same explanation. This is
  correct test authorship, not assertion-weakening.

Non-blocking recommendation for ip-09 docs: the endpoints.md/guarantees
entries may note that propagated inner failures surface `LogStatus.ERROR`
in the response envelope regardless of the inner status — a one-line
accuracy note, consistent with how every existing endpoint already behaves.

## Non-blocking observations

1. **Residual reachable branch**: `scanByTimeRange:562`
   (`!cursorEncodeResult.getSuccess()`) is reachable only via an
   empty-string `_id` on the last returned document (`encode` rejects
   null/empty `lastId`; null `_id` is already guarded+tested at line 556).
   The propagation idiom itself is tested three times over (factory,
   cursor decode, index ensure). Optional follow-up test; not blocking —
   `_id:""` is degenerate data outside the tradeId/updateId contract.
2. `invalidTimeFieldPathsReturnErrorResult` asserts ERROR status but not the
   message text (unlike `assertScanError` used elsewhere) — a wrong-reason
   rejection would still pass. Acceptable given each field maps to a
   distinct rejection clause; noted for completeness.
3. `java.util.Base64`/`java.nio.charset` fully-qualified inline at line 204
   instead of imports — cosmetic.
4. `UniversalScanCursor`'s discarded `ProcessingResult.error(...)` calls
   (already flagged in review-ip-03 observation 2) produce the expected
   doubled ERROR log lines visible in the test output — pre-existing,
   out of scope.

## Findings

No blocking findings. All acceptance criteria verified against the actual
test source and re-run green by the reviewer; the flagged status-downgrade
observation is confirmed factual but is the established repo idiom and does
not violate contract §9 (which governs where statuses originate, and the
inner status is still emitted to the log at construction).

## Follow-up

No re-review required for ip-07. ip-08 may proceed; the orchestrator may
optionally fold observation 1 (empty-`_id` encode-propagation test) and the
ip-09 doc note into later steps.
