# Review — ip-03 (round 1)

- Step: ip-03 — Repository time-range scan implementation
- Stage: implementation → review
- Date: 2026-12-21
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/interfaces/Universal_RepositoryInt.java` (full file, +2 methods at lines 21-22)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Universal_RepositoryImpl.java` (full file; scan core lines 453-573, `ensureScanIndex` 583-605, `extractTimeUs` 611-630, cache field 78)
- `models/universal/TimeRangeScanRequest.java`, `UniversalScanCursor.java`, `TimeRangeIdsPage.java`, `TimeRangeDocumentsPage.java` (ip-02 outputs, read for contract conformance)
- `plan/universal-api-expansion/sections/api-and-security.md` §2-§6, §9 (authoritative contract)
- `PLAN.md` step ip-03 acceptance criteria
- `STATUS.md` implementer report (ip-03 IMPLEMENTED entry)
- Driver check: `javap com.mongodb.client.model.Sorts` on `mongodb-driver-core-5.13.0.jar` — confirmed `compoundSort` does NOT exist; `orderBy(Bson...)` is the compound-sort factory (deviation claim verified)
- Reviewer-run verification: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f infra-plane/pom.xml clean compile -DskipTests` → **BUILD SUCCESS**, 95 source files, Java 21 (clean, not incremental — first `compile` run reported "nothing to compile", re-ran with `clean`)
- `git status`/`git diff --stat`: branch `main-dev`, no commits; ip-03 touched exactly its two assigned files (other dirty files belong to in-flight ip-01/ip-02/ip-06 work)

## Acceptance-criteria verification (exhaustive)

| Criterion | Result |
|---|---|
| filter = `gte(timeField,from) AND lt(timeField,to) AND cursor resume`; sort `(timeField ASC,_id ASC)`; limit pageSize+1 | PASS — lines 513-531; resume predicate `or(gt(timeField,lastTimeUs), and(eq(timeField,lastTimeUs), gt("_id",lastId)))` is exactly the strictly-after `(time,_id)` lexicographic predicate; strict `gt` on both branches → no off-by-one, no overlap/gap vs the sort order; the +1 probe doc is never encoded |
| ids variant `List<String>`; docs variant `List<Document>` | PASS — ids variant projects `_id`+timeField and maps `getString("_id")` (lines 226-237, 533-537); docs variant unprojected full docs |
| index ensure once per (db,col,timeField) SUCCESS; failures never cached; pinned concurrency; EXCEPTION on failure; compound index | PASS — `ensuredScanIndexes` ConcurrentHashMap keyed `db.col.timeField` (line 590); `put` only after successful `createIndex` (596-597); throw → `ProcessingResult.error(EXCEPTION)` (601-604), never cached, next call retries; pinned semantic = check-then-act with benign duplicate idempotent same-spec `createIndex` (documented lines 72-78, 575-582) — one of the two semantics §6 permits; `Indexes.compoundIndex(ascending(timeField), ascending("_id"))` matches sort; scan unreachable without ensure success → never unindexed |
| pageSize = min(limit-or-knob, 10000); hasMore/nextCursor per contract | PASS — lines 495-500, 541-564; `nextCursor` null iff `!hasMore`; cursor encodes LAST RETURNED doc (`pageDocuments.get(returnedCount-1)`), never the probe doc; empty page → INFO success, empty list, hasMore=false |
| timeField validation rejects `_id`, `..`, edge dots; boxed-Long bounds | PASS — lines 473-493; regex `^[A-Za-z_][A-Za-z0-9_.]*$` excludes `$`/operators/brackets (pure BSON path, no injection); explicit `_id`/`..`/leading/trailing `.` rejections cover regex-permitted cases (trailing dot, `..`); null `fromInclusive`/`toExclusive` → ERROR (no silent epoch-0); `from>to` ERROR, equality → empty page |
| compile green | PASS — reviewer ran `clean compile -DskipTests` → BUILD SUCCESS (95 files) |

## Deep-check results (beyond literal acceptance text)

- **BSON type strictness**: PASS. MongoDB comparison query operators (`$gte`/`$lt`/`$gt`/`$eq`) only match within the same BSON type bracket; numeric query values match all numeric BSON types numerically, and String values can never match a numeric bound. A string `timestampUs` is structurally invisible to the scan — the §2 "numeric only" contract is enforced by Mongo semantics, not by an explicit code check. Acceptable; see observation 3.
- **Cursor resume correctness**: PASS. `and(rangeFilter, or(gt(t), and(eq(t), gt(_id))))` combined with sort `(t,_id)` is a textbook keyset-pagination predicate; documents at the cursor position are excluded by strict `gt`; `_id` uniqueness makes the order total.
- **timeField applied uniformly**: PASS. The validated `timeField` string is the single source for filter bounds, sort key, projection (`include(timeField)`), index spec (`ascending(timeField)`), and `extractTimeUs` path traversal — validation at lines 479-485 precedes all uses.
- **Dotted timeField**: handled — `extractTimeUs` (611-630) walks nested Documents segment-by-segment and returns `longValue()` for any `Number`; `Projections.include("a.b")` preserves the nested shape it navigates.
- **ProcessingResult discipline**: PASS. `scanByTimeRange` has its own try/catch → EXCEPTION; both public methods wrap again; validation → `error(ERROR)`; cursor decode/encode errors propagate via `getLog()`; `ensureScanIndex` → EXCEPTION. No exception can escape.
- **Limit edge cases**: PASS. `limit<1` → ERROR before knob fallback; `>10000` clamps via `Math.min`; absent → `getUniversalScanPageSize()`; defensive `pageSize<1` guard (line 500) covers a hypothetically broken knob.
- **Interface**: PASS. Signatures match §5 exactly; placed under `// GET` consistent with file layout.

## Deviations — assessed

1. **ids projection is `_id`+timeField, not literally `_id`-only** (plan §5 text). ACCEPTED — `nextCursor` must encode the last returned doc's timeField value; a `_id`-only projection makes cursor encoding impossible without a second query. Two-field minimal projection, documented in code comment (lines 224-225, 534-535). Correct engineering call.
2. **`Sorts.orderBy` instead of `Sorts.compoundSort`**. VERIFIED — `javap` on driver 5.13.0 shows no `compoundSort`; `orderBy(Bson...)` produces the identical compound sort document. Plan text was loose; deviation is factual.
3. **`extractTimeUs` helper**. ACCEPTED — required for dotted paths; returns null on non-numeric → whole request ERRORs (data anomaly surfaced, never a silently wrong cursor).

## Non-blocking observations

1. **Index-key delimiter collision (design-inherited)**: key `db + "." + col + "." + timeField` can collide when a collection name contains dots — e.g. `(col="a.b", field="c")` vs `(col="a", field="b.c")` in the same db produce the same key, so the second combo would skip `ensureScanIndex` and could run unindexed. The format is prescribed verbatim by approved design §6; requires contrived dotted collection names (Mongo db names cannot contain `.`). Recommend a docs note or future hardening (length-prefix or `\0` delimiter); NOT a blocker — implementation matches the pinned contract.
2. **`UniversalScanCursor` dead `ProcessingResult.error(...)` calls** (ip-02 file, lines 49, 70, 79, 86, 95, 134): each constructs-and-discards an error result — per DP-3510 style, constructing one logs, so malformed-cursor paths emit a spurious extra ERROR line before the real returned error. Cosmetic log noise in an already-APPROVED step; flagged for orchestrator awareness, out of ip-03 scope.
3. **Non-integer numeric timeField**: `extractTimeUs` truncates via `longValue()` (e.g. stored double `1.5` → cursor time `1`). Only reachable if a writer violates the BSON-long contract; numeric range matching itself is unaffected. Acceptable.
4. **Bespoke `// TIME-RANGE SCAN` section label** vs the style's enumerated member sections — trivial; content and ordering otherwise conform (4-space, try/catch everywhere, indexed loops, no streams/lambdas/var, messages end with periods, bracketed values).
5. **Validation ordering**: `FACTORY.getCollection` runs before request validation (lines 468-471), so a null request against an unresolvable db returns the factory error first — identical to all existing ops in this class; consistent, not a defect.

## Findings

No blocking findings. All acceptance criteria verified against the actual code; both claimed deviations verified as necessary/correct; compile independently re-verified green.

## Follow-up

No re-review required for ip-03. ip-07 must still prove the pinned ensure semantics (benign duplicate `createIndex` under racing first-access; failure never cached → retry) per PLAN.md — the implementation provides exactly the semantics to test. Observations 1-2 may be logged as deferred nits.
