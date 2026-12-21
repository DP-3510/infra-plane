# Review — ip-02 (scan models + cursor codec)

- Step: ip-02 — TimeRangeScanRequest, TimeRangeIdsPage, TimeRangeDocumentsPage,
  UniversalScanCursor
- Stage: implementation
- Review round: 1
- Date: 2026-12-21
- Verdict: **APPROVED**

## Evidence inspected

Files (repo `/home/main/Projects/Repositories/own/apps/infra-plane`, branch
`main-dev`, uncommitted; all under new/untracked paths — `git status` shows
`?? models/universal/` and `?? models/` test dir, no other stray changes):

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/models/universal/TimeRangeScanRequest.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/models/universal/TimeRangeIdsPage.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/models/universal/TimeRangeDocumentsPage.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/models/universal/UniversalScanCursor.java`
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/models/universal/UniversalScanCursorTest.java`

Commands run by reviewer (not reused from implementer):

- `mvn -B -ntp -f infra-plane/pom.xml clean compile -DskipTests` → **BUILD SUCCESS**
  (95 source files, Java 21; clean forced recompile).
- `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='UniversalScanCursorTest'` →
  **Tests run: 10, Failures: 0, Errors: 0, Skipped: 0**; BUILD SUCCESS.

Plan inputs: PLAN.md §10 step ip-02, sections/api-and-security.md §2–§4, §9,
STATUS.md (implementer deviation note re: codec visibility).

## Acceptance criteria check

1. **JSON field names — PASS.** Jackson bean naming over the getters yields
   exactly `timeField`, `fromInclusive`, `toExclusive`, `limit`, `cursor` on
   `TimeRangeScanRequest` (fields at lines 10–14, getters 35–48);
   `ids`/`nextCursor`/`hasMore` on `TimeRangeIdsPage`
   (`getHasMore` → property `hasMore`); `documents`/`nextCursor`/`hasMore` on
   `TimeRangeDocumentsPage`. No `@JsonProperty` overrides needed; names match
   api-and-security.md §2–§3 verbatim.
2. **Boxed `Long` bounds — PASS.** `fromInclusive`/`toExclusive` are `Long`
   (nullable → absent binding detectable by ip-03 validation, per F6);
   `limit` is `Integer`; `timeField`/`cursor` `String`.
3. **Cursor codec — PASS** (`UniversalScanCursor.java`):
   - `encode(long,String)` → `Base64.getUrlEncoder()` over UTF-8
     `"<lastTimeUs>:<lastId>"` (lines 43–59); rejects null/empty id with clean
     `ProcessingResult.error`, never throws.
   - `decode(String)` splits on FIRST `:` via `payload.indexOf(':')`
     (line 84) — `_id` containing `:` round-trips; rejects null/empty, bad
     Base64-url (`IllegalArgumentException` → ERROR, lines 75–81), missing
     colon (`separatorIndex <= 0` or trailing colon, line 85), non-numeric
     time (`Long.parseLong` → ERROR, lines 90–97). All failures are
     `ProcessingResult.error`, catch-all → EXCEPTION — ProcessingResult
     discipline holds.
   - `isStrictlyAfter(long,String)` implements the
     `(time > lastTime) OR (time == lastTime AND _id > lastId)` total-order
     predicate (lines 114–137); null id → false; exceptions → logged + false.
4. **10 codec tests — PASS**: `UniversalScanCursorTest` has exactly 10
   `@Test` methods covering round-trip (incl. `:`-containing id and
   `Long.MAX_VALUE` time), null/empty rejection, non-Base64-url, missing
   colon, non-numeric time, empty time/id parts, encode-side id rejection,
   and the full `isStrictlyAfter` truth table. Reviewer-run result: 10/10
   green.
5. **Compile — PASS**: `clean compile` BUILD SUCCESS.

Style check vs `dp3510-java-style` SKILL.md: import header sections, `// SECTION`
comments, one-param-per-line signatures, `ProcessingResult<T>` on all fallible
methods, try/catch → `LogStatus.EXCEPTION` everywhere — conformant. The
class-level comment explicitly documents that the codec is internal, not part
of the JSON contract.

## Findings

None blocking.

## Non-blocking observations

- **Documented deviation (accepted):** PLAN.md §5 labeled the codec
  "package-private", but `Universal_RepositoryImpl` (ip-03) lives in
  `repositories.implementations` — a different package — so `public` is
  required for ip-03 to use it. The implementer flagged this in STATUS.md and
  the class Javadoc-style header comment states it is internal and not part of
  the JSON contract. Justified; no action needed.
- `isStrictlyAfter` uses Java `String.compareTo` (UTF-16 code-unit order).
  Mongo's default string collation is UTF-8 binary (code-point order); the two
  differ only for ids mixing astral-plane chars (U+10000+) with chars in
  U+E000–U+FFFF — a theoretical edge for `_id` strings. The repository's actual
  resume predicate is built server-side via `Filters.or` (ip-03), so this
  helper is a test/reference mirror; not worth changing now, but ip-07 tests
  should not assert astral-id ordering through this helper.
- `decode("")` returns ERROR while callers treat blank cursor as "first page"
  before decoding — documented in the method comment; consistent with §2
  ("absent/null/empty → first page").

## Another review pass required?

No — step is approved as-is.
