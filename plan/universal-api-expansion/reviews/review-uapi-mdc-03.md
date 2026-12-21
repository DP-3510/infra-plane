# Review — uapi-mdc-03 (market-data-collector parser tests + full verification)

- Step: uapi-mdc-03 — Parser test updates + full MDC verification (stage: tests)
- Review round: 1 — 2026-12-22
- Repo: `/home/main/Projects/Repositories/own/apps/market-data-collector` (branch `main-dev`, uncommitted changes; files are untracked `??` in the repo's pre-existing ~86-file dirty state, so content was verified directly, not via git diff)

## Verdict: APPROVED

All acceptance criteria are satisfied with reviewer-produced verification evidence. The recorded production deviation (`ArchiveContentValidator.seriesDocumentKind`) is minimal, correct, and required for correctness — it is accepted.

## Evidence inspected

### 1. Test assertions (verified by reading file contents)

- `src/test/java/.../tools/parsers/TradesJsonParserTest.java:39-42` —
  `toDocumentBuildsContractShape` asserts `document.get("timestampUs")` is
  non-null, `isIntegralNumber()`, and `asLong() == 1_498_793_709_153_000L`,
  which equals the fixture `Trade(..., 1_498_793_709_153_000L, ...)` tradeTime
  (line 29). Payload assertions unchanged and strengthened: exactly 5 elements
  plus a per-element `isTextual()` loop (lines 44-54).
- `src/test/java/.../tools/parsers/BookTickerJsonParserTest.java:73-76` —
  `buildsContractDocument` asserts `timestampUs` present, integral,
  `asLong() == 1_711_756_800_080_000L` == fixture `transactionTime`
  (line 59). Payload: 5 elements, all `isTextual()` (lines 78-89).
- Production writers confirmed consistent: `TradesJsonParser.java:88`
  `put("timestampUs", trade.getTradeTime())` and
  `BookTickerJsonParser.java:80` `put("timestampUs", bookTicker.getTransactionTime())`,
  both inserted between `_id` and the payload array; getters return `long` →
  Jackson integer (BSON long).

### 2. `seriesDocumentKind` deviation — scrutinized

- `src/main/java/.../processing/ArchiveContentValidator.java:694-703`: the
  method iterates `expectedDoc.propertyNames()` and returns the first field
  that is neither `_id` nor `timestampUs`; fallback `"document"`. Correct for
  the new document order `_id, timestampUs, <payload>` produced by both
  parsers, and a no-op for every series doc that has no `timestampUs`.
- `documentKind` is report/log-only — verified: `DocMismatch.documentKind`
  is consumed only by tests/dev-tests and is never branched on by repair
  paths. `IntegrityProcessing.java:934-957` and
  `GenericSeriesIntegrityValidator.java:278-296` use only
  `getId()`/`getCorrectedDocument()`/`getMismatchType()`; the kind string
  appears solely in the WARNING message at
  `ArchiveContentValidator.java:375`. Dev tests assert kind constants only
  for the kline/aggTrade comparators, which are unaffected.
- No other "first field after `_id`" assumption exists: grep for
  `propertyNames()`/field-order patterns across `src/main` and `src/test`
  found only `seriesDocumentKind` (production) and the mirrored test helper
  `payloadFieldOf` (`SeriesIntegrityValidatorsTest.java:610-620`, which
  applies the identical `_id`+`timestampUs` skip). No dev-test asserts
  trades/bookTicker document shape (only `BookDepthStreamingDevTest` checks
  bookDepth `_id`, unaffected).

### 3. FULL-integrity timestampUs comparison — verified

- `storedDocumentMatches` (`ArchiveContentValidator.java:631-651`) iterates
  ALL `expectedDoc.propertyNames()` — `timestampUs` is NOT skipped. A stored
  doc missing the field fails via `storedValueMatches` null check
  (line 684-685); a corrupted value fails the `asText()` equality (line 687).
  Repair then replaces the doc with `correctedDocument` = the expected doc
  (which carries `timestampUs`), so FULL integrity both detects and repairs
  the field. (Note: `trades`/`book_ticker` are `SeriesIntegrityLevel.COUNT`
  in `BinanceArchiveSeriesRegistry.java:46,100`, so this path is exercised by
  `compareSeriesDocumentsDay` directly in tests and would apply if their
  level ever becomes FULL — the comparison itself is correct regardless.)

### 4. Deviation scope judgment

- The step's `touches` listed only test files + inspect-only
  `SeriesIntegrityValidatorsTest`; `ArchiveContentValidator.java` is a
  production file outside that list. However the acceptance criterion
  "SeriesIntegrityValidatorsTest … still pass" is impossible without it:
  `seriesDocumentContentMismatchForEveryShippedKind` asserts
  `getDocumentKind() == payloadField`, which resolved to `timestampUs`
  (implementer reported the exact failure). The fix is the minimal correct
  one — skipping the metadata field preserves the documented meaning of
  `documentKind` ("the payload field name"). Recorded in STATUS.md.
  Non-blocking: future commits should keep this production change in its own
  logically separated commit per the commit-splitting convention.

### 5. Reviewer-produced verification

- `cd /home/main/Projects/Repositories/own/apps/market-data-collector &&
  mvn -B -ntp -f market-data-collector/pom.xml clean verify` →
  **BUILD SUCCESS, Tests run: 108, Failures: 0, Errors: 0, Skipped: 0**
  (6.4s). Matches implementer claim.
- Dev-tests:
  `cd market-data-collector && mvn -q clean compile &&
  mvn -q dependency:build-classpath -Dmdep.outputFile=/tmp/mdc-cp.txt &&
  java -cp "target/classes:$(cat /tmp/mdc-cp.txt)"
  io.github.dp3510.market_data_collector.dev_tests.RunAllDevTests` →
  ends **`ALL_MDC_DEV_TESTS_OK`**, exit 0. Matches implementer claim.

## Findings

Blocking: none.

Non-blocking observations:

1. The production change to `ArchiveContentValidator.seriesDocumentKind`
   exceeds the step's declared `touches`; it is justified and recorded, but
   should be called out in the step's commit split when publication happens.
2. `storedValueMatches` compares scalars via `asText()`, so a stored
   `timestampUs` serialized as a JSON *string* with the same digits would
   compare equal — pre-existing semantics shared by every field, not a new
   gap introduced by this step.
3. `docs/service/data-models.md:115` already shows `timestampUs` inside the
   `trade` payload array example (element name, not the new top-level field);
   updating the stored-document examples is uapi-mdc-04's scope — no action
   here.

## Next review pass

Not required for this step. uapi-mdc-04 (docs sync) may proceed.
