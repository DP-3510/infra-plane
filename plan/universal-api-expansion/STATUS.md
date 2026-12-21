# STATUS — universal-api-expansion

- state: APPROVED
- created: 2026-12-21
- work type: impr (API expansion, backward-compatible additions only)
- purpose branch: main-dev (author's main development branch; both repos public, dev-first rule applies)

## Scope (user-approved framing)

Extend infra-plane's universal REST API and infra-plane-integration-sdk with the
generic document-access primitives QREnet needs. Known driver: FE series loaders
cannot fetch event-keyed documents (`trades`, `bookTicker` — `_id` = tradeId /
updateId, not time-ordered) because the universal API only supports
fetch-by-id / fetch-many-by-id. User requirement: every new endpoint MUST go
through the existing security model (`SecurityController.hasPermittionForActionInCollection`
→ `ValidateAction.serviceToCollection` per-db/per-collection permissions,
`Auth-Clear-Key` SHA-256 auth).

## Write targets (two repos)

- `/home/main/Projects/Repositories/own/apps/infra-plane` — REST controllers,
  services, repositories, security, docs, tests.
- `/home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk` —
  public SDK adapter surface (new request builders + adapter methods).

## Read-only evidence roots

- `/home/main/Projects/Repositories/own/apps/feature-engine` — series loaders,
  fetch call patterns, event-keyed doc shapes consumed.
- `/home/main/Projects/Repositories/own/apps/market-data-collector` — stored
  document `_id`/field shapes for trades/bookTicker (what a time-range query
  can key on).
- `/home/main/Projects/Repositories/own/apps/quant-research-engine` — any
  additional universal-API needs.
- `/home/main/Projects/Repositories/own/sdks/market-data-sdk`, `quant-sdk` —
  model contracts.

## Step states

### ip-01 — Add UNIVERSAL_SCAN_PAGE_SIZE perf knob
- state: APPROVED
- review verdict: APPROVED — `reviews/review-ip-01.md` (round 1, 2026-12-21).
  Reviewer re-ran `mvn -B -ntp -f infra-plane/pom.xml clean compile -DskipTests`
  → BUILD SUCCESS (95 files); verified full 5-ctor matrix, ARE_SET semantics,
  env parse `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` default 1000 with `<= 0`
  all-or-nothing rejection, getter, and stats-command row.
- agent note: implementer subagent started 2026-12-22; env knob
  `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` (default 1000, >=1, all-or-nothing) on
  main-dev branch, no commits.
- completion note (2026-12-21, resumed implementer): verified on-disk state
  fully satisfies acceptance — no further edits needed. Full ctor matrix present:
  `()` (defaults incl. `UNIVERSAL_SCAN_PAGE_SIZE = 1000`, `ARE_SET=false`),
  `(long,int,int)` delegates with scan default 1000, `(long,int,int,int)` NEW,
  `(long,int,int,LxSecurityPolicyInt)` existing policy overload preserved
  (delegates with scan default 1000), `(long,int,int,int,LxSecurityPolicyInt)`
  NEW single full ctor (`ARE_SET=true`, null policy → `OpenSecurityPolicyModule`).
  Getter `getUniversalScanPageSize()` present; field is `public final int`.
  Builder parses `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` via
  `environment.parseInt(..., 1000)` in the all-or-nothing chain and rejects
  `<= 0` failing the whole build. `InfraPlanePerformanceStatsCommand` prints the
  `UNIVERSAL_SCAN_PAGE_SIZE` row.
- files changed: `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/InfraPlanePerformanceModule.java`,
  `infra-plane/src/main/java/io/github/dp3510/infra_plane/builders/env/modules/InfraPlanePerformanceModuleBuilder.java`,
  `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/status/InfraPlanePerformanceStatsCommand.java`.
- verification: `cd /home/main/Projects/Repositories/own/apps/infra-plane &&
  mvn -B -ntp -f infra-plane/pom.xml -DskipTests compile` → BUILD SUCCESS
  (95 source files, Java 21).

### uapi-fe-01 — Scan seam in the loader pipeline (no SDK dependency)
- state: IMPLEMENTED
- agent note: implementer subagent resumed after a crash and completed the
  partial work; feature-engine repo, no commits, existing dirty state
  untouched. Resumed state found: gateway default method + abstract-loader
  header/signature already in place; scan helper, loadSeries call-site,
  concrete loaders and comment updates were missing. See Implementation
  notes for the full evidence entry.

Planning artifacts written by planner subagent (API/provider side):

- `PLAN.md` — master plan, 14 sections, 13 provider steps (ip-01..ip-09, sdk-01..sdk-03, verify); 22 total incl. 9 consumer steps (uapi-mdc-01..04, uapi-fe-01..05) owned by the consumer planner.
- `sections/api-and-security.md` — endpoint/contract/security/index design + consumer hand-off.
- `sections/sdk-surface.md` — SDK additions, BC analysis, test plan.

Key decisions recorded: BOTH `fetch-ids-by-time-range` and `fetch-docs-by-time-range`
endpoints; top-level numeric `timestampUs` contract field (MDC writes it, no backfill —
empty series DBs); lazy compound index `(timeField,_id)` ensured by infra-plane;
opaque Base64-url cursor `"<lastTimeUs>:<lastId>"`; page ceiling 10000, default via new
`INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` (1000); `Permissions_Model.READ` gate.

User decisions (2026-12-21, PLAN §13 resolved): BOTH endpoints; lazy auto-index;
generic validated `timeField`; field name `timestampUs` (rejected then reinstated —
"use before rejected name"); `limit` clamps at 10000; controller tests via real
service+repo+fakes chain, live e2e manual/evidence-gated.

## Provisioning applied (2026-12-21, live infra-plane)

- Service grants expanded via `/services/replace-by-id` (snapshots in /tmp):
  MDC RW on 77 new series collections (17 DBs); FE READ on same 77 + RWD on 12 new
  feature collections; QRE READ on 12 feature collections + RWD on 8 new
  quant_research_reports collections. Verified: mdc 23 dbs/97 cols, fe 24/125,
  qre 8/77.
- `quant-research-net-01-shared-config-01`: 17 `{market}_{series}_db_name` keys
  added (liquidations keys deliberately absent — series skipped, DBs not
  provisioned). usdm/coinm agg_trades values confirmed per-market DBs.
- `quant-research-engine-config-01`: 9 optional collection-name keys made
  explicit (mirror_runs + 8 ML collections).
- Repo presets synced: 3× reference-shared-config-01.json (17 keys + agg_trades
  fix) and quant-research-engine-config-01.json (mirror_runs key).

## Next

STAGE 3 step execution on `main-dev` branches across infra-plane,
infra-plane-integration-sdk, market-data-collector, feature-engine.

## Critique revision log (append-only)

- 2026-12-21 — Applied critic-api-design findings F1-F7 + critic-completeness advisories:
  - F1: ip-07 now requires a concurrency test for `ensuredScanIndexes` (racing
    first-access pinned semantics + createIndex-failure-never-cached); PLAN.md §11
    jcstress waiver reworded to cite the ip-07 test as the concurrency proof.
  - F2: full `InfraPlanePerformanceModule` ctor matrix spelled out in
    api-and-security.md §10 and ip-01 (existing `(long,int,int,LxSecurityPolicyInt)`
    policy overload preserved; new `(long,int,int,int)` and
    `(long,int,int,int,LxSecurityPolicyInt)`).
  - F3: `InfraPlanePerformanceStatsCommand` `UNIVERSAL_SCAN_PAGE_SIZE` row added to
    ip-01 touches/acceptance and api-and-security.md §10.
  - F4: api-and-security.md §6 documents index-ensure limitations (failures uncached,
    unbounded user-keyed cache, ~64-index cap → EXCEPTION, synchronous first-hit cost).
  - F5: api-and-security.md §9 documents transport-level deserialization errors
    escaping the ProcessingResult envelope (HTTP 4xx/5xx boundary caveat).
  - F6: `fromInclusive`/`toExclusive` changed to boxed `Long` (absent → ERROR, no
    silent epoch-0); `timeField` edge rejections (`_id`, `..`, edge dots) pinned with
    test cases in ip-03/ip-07 and §2/§9.
  - F7: api-and-security.md §5 corrected — service injects concrete
    `Universal_RepositoryImpl`, interface addition is for consistency only.
  - Advisory (a): api-and-security.md §3 cursor text tightened to the single decided
    encoding `Base64-url("<lastTimeUs>:<lastId>")`, split on first `:`.
  - Advisory (b): step counts corrected — 13 provider + 9 consumer = 22 total.
  - Advisory (c): consumer-steps.md uapi-fe-01 touches trimmed — removed
    KlinesDataLoader/AggTradesDataLoader (do not extend AbstractSeriesDataLoader).

## Implementation notes

- 2026-12-21 — sdk-01 IMPLEMENTING → IMPLEMENTED: implementer subagent added 2 endpoint constants
  (`UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT`, `UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT`),
  2 `AnyDataRequestsBuilder` POST methods, 2 `InfraPlaneAdapter` methods in the
  infra-plane-integration-sdk repo (branch main-dev, no commits).
  IMPLEMENTED: files changed in sdk repo —
  `infra-plane-integration-sdk/src/main/java/io/github/dp3510/infra_plane_integration_sdk/modules/EndPointModule.java`
  (+`UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT`=`/fetch-ids-by-time-range`,
  +`UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT`=`/fetch-docs-by-time-range`,
  placed in the UNIVERSAL GET block after `UNIVERSAL_FETCH_MANY_BY_ID_END_POINT`),
  `tools/adapters/infra_plane/request_builders/AnyDataRequestsBuilder.java`
  (+`fetchIdsByTimeRange`/`fetchDocsByTimeRange`, POST `buildJsonPostRequest(uri,
  request.toString())`, `?dataBaseName=<enc>&collectionName=<enc>` query params,
  try/catch → `ProcessingResult.error(EXCEPTION, ...)`),
  `tools/adapters/infra_plane/InfraPlaneAdapter.java` (+`fetchIdsByTimeRange`/
  `fetchDocsByTimeRange` returning `ProcessingResult<JsonNode>`; skeleton
  `checkBeforeProcessing` → `validateInputArgs` (3 args) → `validateRequestBody
  (request,"request")` → builder → `sendRequest`).
  Verification: `cd /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk
  && mvn -B -ntp -f infra-plane-integration-sdk/pom.xml -DskipTests compile`
  → BUILD SUCCESS (24 source files, Java 21). `git diff --check` clean.
  Deviations: none. Pre-existing uncommitted `M AGENTS.md` in the SDK repo left
  untouched. Server-side constants (ip-05) not yet landed; SDK constants use the
  contract-fixed path strings from api-and-security.md §1 verbatim.

## Consumer-side planning (planner subagent)

Written:

- `sections/consumer-contract.md` — aligned to the DECIDED provider contract
  (api-and-security.md): `timestampUs` BSON-long field confirmed; MDC parser
  edits (`TradesJsonParser.toDocument`, `BookTickerJsonParser.buildDocument`);
  FE seam = `UniversalDocumentsGatewayInt.fetchIdsByTimeRange` (transitional
  `default` until sdk-01 lands) + paged-scan helper on
  `AbstractSeriesDataLoader`; `candidateDocumentIds` signature gains resolved
  storage; three test fakes must implement the scan.
- `sections/consumer-steps.md` — 4 MDC steps (`uapi-mdc-01..04`) + 5 FE steps
  (`uapi-fe-01..05`); only `uapi-fe-04` depends on `sdk-01` + SDK SNAPSHOT
  install. Verified in code: doc shapes, COUNT-level integrity (no content
  compare), `protected` candidateDocumentIds seam (public SeriesDataLoaderInt
  untouched), loader registry wiring, dev-test skip assertions that must be
  updated (SeriesDataLoaderDevTest, MicrostructureStrategyDevTest).

## Step execution

### ip-08 — IMPLEMENTED (2026-12-22)

- Agent note: implementer subagent added service-gate, controller auth-path,
  and perf-knob builder/module/stats test coverage. infra-plane repo, branch
  main-dev, no commits; ip-07's untracked `UniversalScanRepositoryTest.java`
  and in-flight `RepositoryTestFakes.java` changes left untouched — new test
  classes only plus additive cases in the existing perf-module/builder/stats
  test files. No mocking framework in the pom, so controller tests run the
  real service+repo+RepositoryTestFakes chain per the approved plan.
- Files changed:
  - NEW `infra-plane/src/test/java/io/github/dp3510/infra_plane/services/UniversalServiceScanTest.java`
    (7 tests): unregistered-service denial → SECURITY "Access denied." for
    BOTH scan methods with the repository factory provably untouched
    (empty findCalls + indexSpecs); ungranted-collection denial; auth-hash
    mismatch denial; authorized ids/docs scans reaching the repo (scripted
    page returned, find pipeline + exactly-once index ensure recorded);
    repository validation ERROR propagating through the gate unchanged.
    Service seeded via `SavedServices` RAM cache (QuickEntitiesAccess
    resolves without repository modules), repo = real
    `Universal_RepositoryImpl` over `RepositoryTestFakes`.
  - NEW `infra-plane/src/test/java/io/github/dp3510/infra_plane/controllers/UniversalControllerScanTest.java`
    (7 tests): empty AND null `Auth-Clear-Key` short-circuit on both
    endpoints → ERROR result before the service (ERROR status proves
    short-circuit — a reached service would return SECURITY/SUCCESS),
    factory untouched; reflective wiring check — `@PostMapping` values equal
    the `EndPointModule` constants, constants pinned to the contract strings,
    class-level `@RequestMapping` = `/infra-plane/universal`; full real-chain
    success for both endpoints (clear key → `AuthHashSupport` SHA-256 →
    service READ gate → repo scan → page); wrong clear key → SECURITY
    denial with zero repository traffic.
  - `infra-plane/src/test/java/io/github/dp3510/infra_plane/modules/InfraPlanePerformanceModuleTest.java`
    (+5 tests): full ctor matrix — `UNIVERSAL_SCAN_PAGE_SIZE` default 1000 in
    every overload that omits it (incl. the preserved 4-arg
    `LxSecurityPolicyInt` policy overload), explicit value via the new
    4-arg-int and 5-arg ctors with `ARE_SET=true`, `assertSame` policy
    injection on both policy overloads, `resolve()` fallback default.
  - `infra-plane/src/test/java/io/github/dp3510/infra_plane/builders/env/modules/InfraPlanePerformanceModuleBuilderTest.java`
    (+3 tests, 2 assertions added to existing): `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`
    env parse → 42; default 1000 on empty env; `0`, `-3`, and non-numeric
    values each fail the WHOLE build (`success=false`, `data=null`).
  - `infra-plane/src/test/java/io/github/dp3510/infra_plane/commands/status/InfraPlanePerformanceStatsCommandTest.java`
    (+4 assertions, 1 ctor arg): `UNIVERSAL_SCAN_PAGE_SIZE` row absent when
    NOT_REGISTERED, prints `42` for a configured module (4-arg ctor) and
    `1000` for the default module.
- Verification:
  1. `cd /home/main/Projects/Repositories/own/apps/infra-plane &&
     mvn -B -ntp -f infra-plane/pom.xml test -Dtest='UniversalServiceScanTest,
     UniversalControllerScanTest,InfraPlanePerformanceModuleTest,
     InfraPlanePerformanceModuleBuilderTest,InfraPlanePerformanceStatsCommandTest'`
     → BUILD SUCCESS, Tests run: 37, Failures: 0, Errors: 0.
  2. `cd /home/main/Projects/Repositories/own/apps/infra-plane &&
     mvn -B -ntp -f infra-plane/pom.xml test` → BUILD SUCCESS,
     Tests run: 278, Failures: 0, Errors: 0, Skipped: 0. Per-class: my
     classes green (UniversalServiceScanTest 7, UniversalControllerScanTest
     7, InfraPlanePerformanceModuleTest 9, BuilderTest 11, StatsCommandTest
     3); ip-07's in-flight `UniversalScanRepositoryTest` also green (29) —
     its files were not touched by this step.
  3. `git diff --check` clean; branch main-dev, no commits.
- Deviations: none. Note: `git status` shows ip-07's untracked
  `UniversalScanRepositoryTest.java` and the ip-06 `RepositoryTestFakes.java`
  modification — both pre-existing/other-agent work, read but never edited.
- Ready for independent review.

### ip-08 — APPROVED (2026-12-22)

- Verdict: APPROVED — see `reviews/review-ip-08.md`.
- Reviewer independently verified: service tests prove the READ gate —
  SECURITY "Access denied." on unregistered-service/ungranted-collection/hash-
  mismatch denials with `findCalls`+`indexSpecs` provably empty, success reaches
  the repo via `RepositoryTestFakes`, repo validation ERROR propagates
  unchanged. Controller tests prove the auth-hash short-circuit (ERROR before
  service, factory untouched) and pin `@PostMapping`/`@RequestMapping` wiring to
  `EndPointModule` constants and `/infra-plane/universal`; wrong clear key →
  SECURITY with zero repo traffic. Module/builder/stats tests cover the full
  ctor matrix incl. both policy overloads, env parse/default/`<=0`/non-numeric
  rejection, and the stats row (absent/configured/default).
- Reviewer-run evidence: `mvn -B -ntp -f infra-plane/pom.xml test` → BUILD
  SUCCESS, Tests run: 278, Failures: 0, Errors: 0, Skipped: 0; per-class counts
  match the implementer claim (7+7+9+11+3 = 37 targeted).
- No findings; two non-blocking observations recorded in the review file.

### ip-05 — APPROVED (2026-12-22)

- Verdict: APPROVED — see `reviews/review-ip-05.md`.
- Reviewer independently verified: 2 `EndPointModule` constants
  (`/fetch-ids-by-time-range`, `/fetch-docs-by-time-range`) byte-identical to SDK
  `EndPointModule.java:33-34`; full path `/infra-plane/universal/...` via
  `ROOT_END_POINT`+`UNIVERSAL_ROOT_ENDPOINT`; both endpoints `@PostMapping` in the
  READ section with identical header/param/body binding to `fetchManyById`;
  `AuthHashSupport.hashAuthClearKey` failure returns error BEFORE service call;
  `@RequestBody TimeRangeScanRequest`; delegates to ip-04 service methods with
  correct arg order; READ gate stays inside service (no controller bypass).
- Verification (reviewer-run): `mvn -B -ntp -f infra-plane/pom.xml clean
  compile -DskipTests` → BUILD SUCCESS; `git diff --check` clean; branch
  main-dev, no commits. Non-blocking: cosmetic missing blank line between
  endpoint pairs (matches file's existing convention).
- Reviewer note: independent review started; verifying endpoint paths vs SDK

### sdk-01 — APPROVED (2026-12-22)

- Reviewer note: independent review started; checking diff, contract strings,
  skeleton, BC, style, compile.
- Verdict: APPROVED — verdict file `reviews/review-sdk-01.md`. Reviewer-verified:
  endpoint strings byte-identical to api-and-security.md §1; builder POST +
  encoded query params + `request.toString()` body + error-not-throw matching
  siblings; adapter skeleton identical to `fetchDocsById`; purely additive (BC
  safe); `clean compile` BUILD SUCCESS (24 files); `git diff --check` clean;
  branch main-dev, no commits. Non-blocking: pre-existing unrelated `AGENTS.md`
  dirty state must not be swept into the sdk-01 commit.

### ip-02 — APPROVED (2026-12-21)

- Verdict: APPROVED — see `reviews/review-ip-02.md`.
- Reviewer independently ran `mvn -B -ntp -f infra-plane/pom.xml clean compile
  -DskipTests` → BUILD SUCCESS (95 files) and `mvn -B -ntp -f infra-plane/pom.xml
  test -Dtest='UniversalScanCursorTest'` → Tests run: 10, Failures: 0, Errors: 0.
- Verified JSON field names (`timeField`/`fromInclusive`/`toExclusive`/`limit`/
  `cursor`; `ids`/`documents`, `nextCursor`, `hasMore`), boxed `Long` bounds,
  Base64-url cursor `"<lastTimeUs>:<lastId>"` split on FIRST `:`, malformed
  rejection via `ProcessingResult.error` only, and the strictly-after
  predicate. Accepted deviation: `UniversalScanCursor` is `public` (plan §5 said
  package-private) because `Universal_RepositoryImpl` lives in a different
  package — documented in STATUS.md and the class header.

### ip-02 — IMPLEMENTED (2026-12-21, resumed implementer)

- Agent note: implementer subagent creating 4 new classes under
  `io.github.dp3510.infra_plane.models.universal` (TimeRangeScanRequest,
  TimeRangeIdsPage, TimeRangeDocumentsPage, UniversalScanCursor) plus a codec
  unit test. Branch main-dev, no commits.
- Completion note (2026-12-21): the 3 model classes were already on disk and
  verified against api-and-security.md §2-§3 — request fields
  `timeField`/`fromInclusive`/`toExclusive`/`limit`/`cursor` with boxed `Long`
  bounds and `Integer limit`; page fields `ids`/`documents`, `nextCursor`,
  `hasMore` with getters/setters for Jackson. Created the missing
  `UniversalScanCursor` codec and `UniversalScanCursorTest`.
- files changed/created:
  `infra-plane/src/main/java/io/github/dp3510/infra_plane/models/universal/TimeRangeScanRequest.java` (pre-existing, verified),
  `.../TimeRangeIdsPage.java` (pre-existing, verified),
  `.../TimeRangeDocumentsPage.java` (pre-existing, verified),
  `.../UniversalScanCursor.java` (NEW — public class; see deviation),
  `infra-plane/src/test/java/io/github/dp3510/infra_plane/models/universal/UniversalScanCursorTest.java` (NEW, 10 tests).
- `UniversalScanCursor`: `encode(long,String)` → Base64-url `"<lastTimeUs>:<lastId>"`;
  `decode(String)` splits on FIRST `:` (ids may contain `:`), rejects null/empty,
  non-Base64-url, missing colon, non-numeric time, empty id — all clean
  `ProcessingResult.error`, never throws; `isStrictlyAfter(timeUs,id)` implements
  the `(time,_id)` strictly-after resume predicate.
- verification: `mvn -B -ntp -f infra-plane/pom.xml -DskipTests compile` →
  BUILD SUCCESS; `mvn -B -ntp -f infra-plane/pom.xml test
  -Dtest='UniversalScanCursorTest'` → Tests run: 10, Failures: 0, Errors: 0.
- deviation: plan §5 called the codec "package-private", but
  `Universal_RepositoryImpl` (ip-03) lives in `repositories.implementations` —
  a different package — so the class is `public` (documented as internal, not
  part of the JSON contract). No other deviations; ready for review.

### sdk-02 — APPROVED (2026-12-22)

- Verdict: APPROVED — see `reviews/review-sdk-02.md`.
- Reviewer independently verified: test file diff is purely additive (+185/−0);
  all 6 new tests assert POST method, URI path via EndPointModule constants
  (`/infra-plane/universal/fetch-*-by-time-range`), URL-encoded
  `dataBaseName`/`collectionName` (`my+db%26x%3D1`, `col%3F%2F` + raw-name
  absence check), body == `request.toString()` read back from the
  BodyPublisher, `Request-Maker-Id`/`Auth-Clear-Key`/`Content-Type` headers
  (matching `BaseRequestsBuilder`), SECURITY propagation on missing clear key,
  and error-not-throw on null JsonNode request — mirroring existing test
  patterns. Reviewer ran
  `mvn -B -ntp -f infra-plane-integration-sdk/pom.xml test -Dtest=RequestsBuilderContractTest`
  → Tests run: 19, Failures: 0, Errors: 0. `git diff --check` clean; branch
  main-dev, no commits; only the test file touched by this step (sdk-01 main
  sources and pre-existing `AGENTS.md` dirty state untouched).
- Agent note: implementer subagent extended `RequestsBuilderContractTest` in the
  infra-plane-integration-sdk repo (branch main-dev, no commits) with cases for
  `fetchIdsByTimeRange`/`fetchDocsByTimeRange`: POST method, URI path + encoded
  `dataBaseName`/`collectionName` params, serialized body, headers, and
  SECURITY-propagation error paths.
- IMPLEMENTED: file changed —
  `infra-plane-integration-sdk/src/test/java/io/github/dp3510/infra_plane_integration_sdk/tools/adapters/infra_plane/request_builders/RequestsBuilderContractTest.java`
  (+6 tests: `fetchIdsByTimeRangeUsesPostWithEncodedParamsAndScanBody`,
  `fetchDocsByTimeRangeUsesPostWithEncodedParamsAndScanBody` — assert POST, URI
  path via EndPointModule constants, URL-encoded `dataBaseName=my+db%26x%3D1` /
  `collectionName=col%3F%2F`, `Request-Maker-Id`/`Auth-Clear-Key`/`Content-Type`
  headers, and body == `request.toString()` read back from the BodyPublisher via
  a `readBody` Flow.Subscriber helper; `fetchIdsByTimeRangeMissingClearKeyPropagatesSecurityLogStatus`,
  `fetchDocsByTimeRangeMissingClearKeyPropagatesSecurityLogStatus` — SECURITY
  propagation; `nullJsonNodeTimeRangeIdsRequestReturnsErrorResultInsteadOfThrowing`,
  `nullJsonNodeTimeRangeDocsRequestReturnsErrorResultInsteadOfThrowing` —
  error-not-throw on null JsonNode request). Helpers `timeRangeRequest` /
  `readBody` added; imports extended (java.io.ByteArrayOutputStream,
  java.nio.ByteBuffer, java.nio.charset.StandardCharsets,
  java.util.concurrent.{CountDownLatch,Flow,TimeUnit},
  java.util.concurrent.atomic.AtomicReference).
- Verification: `cd /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk
  && mvn -B -ntp -f infra-plane-integration-sdk/pom.xml test -Dtest=RequestsBuilderContractTest`
  → BUILD SUCCESS, Tests run: 19, Failures: 0, Errors: 0, Skipped: 0.
  `git diff --check` clean. Branch main-dev, no commits.
- Deviations: none functional. `HttpRequest.bodyPublisher()` returns
  `Optional<BodyPublisher>` emitting `ByteBuffer` items on this JDK — helper
  uses `orElseThrow()` + `Flow.Subscriber<ByteBuffer>` (test-only idiom, allowed
  by style: tests may use normal JUnit idioms). Pre-existing unrelated dirty
  `AGENTS.md` and sdk-01's uncommitted main-source changes left untouched.

### uapi-mdc-01 — IMPLEMENTING (2026-12-21)

- Agent note: contract-amendment docs step for market-data-collector
  (`notes/binance-archive-series-contract.md`). Amending §4 preamble,
  §4.2 trades, §4.6 book_ticker, and §10 change control for the top-level
  numeric `timestampUs` field per consumer-contract.md §1-§3 and provider
  decision api-and-security.md §7. No code touched; no commits.
### uapi-mdc-02 — IMPLEMENTED (2026-12-22)

- Files changed in market-data-collector repo (branch main-dev, no commits):
  `market-data-collector/src/main/java/io/github/dp3510/market_data_collector/tools/parsers/TradesJsonParser.java`
  — `toDocument` adds `documentNode.put("timestampUs", trade.getTradeTime());`
  after the `_id` put (Jackson `put(String, long)` → JSON integer, not
  String); class-header comment now mentions the top-level numeric
  `timestampUs` field.
  `.../tools/parsers/BookTickerJsonParser.java` — `buildDocument` adds
  `documentNode.put("timestampUs", bookTicker.getTransactionTime());` after
  `_id`; class-header comment updated likewise.
- Positional payload arrays byte-identical (5 String elements, same order —
  untouched code paths).
- Verification: `cd /home/main/Projects/Repositories/own/apps/market-data-collector
  && mvn -B -ntp -f market-data-collector/pom.xml clean compile` →
  BUILD SUCCESS (127 source files, Java 21, 3.6s).
- Deviations: none. Note: both parser files are untracked in git (the repo's
  existing ~86-file uncommitted state) so `git diff` shows nothing; edits
  verified by grep and compile. No commits, no branch ops; other dirty state
  untouched.
- Ready for independent review.

### uapi-mdc-02 — APPROVED (2026-12-22)

- Verdict: APPROVED — see `reviews/review-uapi-mdc-02.md`.
- Reviewer independently verified by reading file contents (both parsers are
  untracked `??` in the repo's pre-existing dirty state — no git diff
  available): `TradesJsonParser.java:88` adds
  `documentNode.put("timestampUs", trade.getTradeTime())` after `_id`;
  `BookTickerJsonParser.java:80` adds
  `documentNode.put("timestampUs", bookTicker.getTransactionTime())` after
  `_id`. Both getters return `long` → Jackson `put(String,long)` emits a
  JSON integer (BSON long), not a String. Payload arrays unchanged: 5 String
  elements each, same order; `timestampUs` and the positional timestamp
  element (`trade[3]`/`bookTicker[4]`) read the SAME source field
  (`getTradeTime`/`getTransactionTime`) so values are identical per doc.
  Header comments updated in both files. No unrelated changes; no commits.
- Reviewer-produced verification: `cd market-data-collector && mvn -B -ntp
  -f market-data-collector/pom.xml clean compile` → BUILD SUCCESS (127
  source files, Java 21).
- Next step: uapi-mdc-03 (parser test assertions + full verify + dev-tests).

### uapi-mdc-01 — IMPLEMENTED (2026-12-21)

- Files changed: `market-data-collector/market-data-collector/notes/binance-archive-series-contract.md` only.
  - §4 preamble: JSON-number rule now reads "counts, the funding interval, and the top-level `timestampUs` query field on the event-keyed series (§4.2, §4.6)".
  - §4.2 `trades`: JSON example gains `"timestampUs": <integer>`; prose states it duplicates `trade[3]` as a JSON number for indexed range scans.
  - §4.6 `book_ticker`: JSON example gains `"timestampUs": <integer>`; prose states it duplicates `bookTicker[4]`.
  - §10: new "Amendments" subsection records amendment A-1 (2026-12-21) with rationale — numeric indexable time field for the bounded scan primitive; positional String elements cannot serve lexicographic range scans; no migration (empty series DBs).
- Verification: `cd market-data-collector && bash tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint 0 issues, links OK, mermaid OK, freshness OK).
- No commits, no branch ops; repo left on its existing dirty state.
- Ready for independent review.

### uapi-fe-01 — APPROVED (2026-12-22)

- Reviewer note: independent review completed; verdict APPROVED — see
  `reviews/review-uapi-fe-01.md`. Reviewer-verified: contract field names
  verbatim (`timeField`/`fromInclusive`/`toExclusive`/`limit`/`cursor` →
  `ids`/`nextCursor`/`hasMore`, `timeField="timestampUs"`), page loop
  terminates on `hasMore==false`, cursor passed verbatim, `limit` =
  `maxIdsPerRequest`, interruption checked per page (before+after fetch),
  `SeriesDataLoaderInt.loadSeries` signature and fetch/filter/sort core
  untouched, gateway default signature matches sdk-surface.md §1, grid
  loaders mechanical-only, comment updates complete. Reviewer ran
  `cd feature-engine/feature-engine && mvn -B -ntp clean verify` → BUILD
  SUCCESS, 690 tests green. No blocking findings; 5 non-blocking
  observations recorded in the verdict file. Next: uapi-fe-02.
- state: APPROVED

### uapi-fe-01 — IMPLEMENTED (2026-12-21, resumed after crash)

- Files changed (all under `feature-engine/feature-engine/src/main/java/io/github/dp3510/feature_engine/`):
  - `interfaces/UniversalDocumentsGatewayInt.java` — `fetchIdsByTimeRange(JsonNode, String, String)` default method returning WARNING (was already present from the interrupted run; default message amended to name the event-keyed clean-skip reason so the pre-fe-02 `SeriesDataLoaderTest.eventKeyedSeriesReportCleanWarningSkips` assertion stays truthful).
  - `additional_modules/loaders/raw_market_data/AbstractSeriesDataLoader.java` — `candidateDocumentIds` abstract signature gained resolved `dataBaseName`/`collectionName` (narrower option per plan; `MarketDataStorage` NOT passed); `loadSeries` resolves `collectionName` before the call and passes both names; NEW protected `scanCandidateDocumentIdsByTimeRange(rangeStartMicros, rangeEndMicros, dataBaseName, collectionName, timeField, interruptionState)` implementing the §4.2 page loop: request `{timeField, fromInclusive, toExclusive, limit=maxIdsPerRequest, cursor?}`, accumulates `ids`, validates page shape (object/`ids` array/textual ids/boolean `hasMore`/usable `nextCursor` when `hasMore`), propagates gateway `ProcessingResult` errors unchanged (status+message), interruption checked before AND after each page fetch, terminates on `hasMore == false`, passes `nextCursor` back verbatim; class header already described the scan path.
  - `additional_modules/loaders/raw_market_data/TradesDataLoader.java` + `BookTickerDataLoader.java` — `candidateDocumentIds` overrides updated to the new signature and delegate to the scan helper with `timeField="timestampUs"`; stale "no bounded scan" header comments rewritten.
  - `additional_modules/loaders/raw_market_data/{KlineVariantDataLoader,DerivativesMetricsDataLoader,FundingRateDataLoader,BookDepthDataLoader}.java` — mechanical signature updates only (new params unused; still delegate to `gridCandidateDocumentIds`). KlinesDataLoader/AggTradesDataLoader untouched (do not extend the abstract loader).
  - `interfaces/SeriesDataLoaderInt.java` — javadoc now describes grid vs timestampUs-scan enumeration and bounded id-chunked fetch; `loadSeries` signature unchanged.
  - `processing/handlers/SeriesInputAssembler.java` — class header + `loadDeclaredSeries` comment updated: WARNING clean skips now read "disabled series, interruption or a gateway without bounded scan support" (was "disabled or event-keyed series").
  - `processing/strategies/microstructure/MicrostructureSeriesExec.java` — coverage-gate comment + absent-series WARNING message no longer claim "no bounded scan path exists"; message now says the loader clean-skipped (disabled series, interruption or missing bounded scan support).
- Untouched per plan: fetch chunk loop, `[start,end)` filter, global sort, `SeriesDataLoaderInt.loadSeries` signature, all test/dev-test files (uapi-fe-02/uapi-fe-03 own those).
- Verification: `cd feature-engine && mvn -B -ntp clean verify` → BUILD SUCCESS, `Tests run: 690, Failures: 0, Errors: 0, Skipped: 0` (incl. `SeriesDataLoaderTest` 8/8 green — the trades WARNING skip still surfaces via the transitional default gateway until uapi-fe-04).
- Deviations: (1) `candidateDocumentIds` takes `(dataBaseName, collectionName)` strings — the plan's narrower allowed option, chosen by the interrupted run and kept; (2) `SeriesInputAssembler` class-header comment (~line 44) also updated alongside the sanctioned ~line 447 comment — same stale wording, same file; (3) default gateway WARNING message now mentions event-keyed series to keep the pre-fe-02 test truthful — propagation of gateway errors remains verbatim.
- Ready for independent review.

### uapi-mdc-01 — APPROVED (2026-12-22)

- Verdict: APPROVED — see `reviews/review-uapi-mdc-01.md`.
- Reviewer independently re-ran `bash tools/docs/check-docs.sh` → `docs checks: OK`;
  verified §4 preamble carve-out, §4.2/§4.6 `"timestampUs": <integer>` examples +
  duplication prose, and §10 amendment A-1 (rationale: numeric indexable field,
  empty DBs → no migration, doc-first). Contract claims match
  consumer-contract.md §1-§3. Only the contract file touched; no commits.

### uapi-mdc-03 — APPROVED (2026-12-22)

- Verdict: APPROVED — see `reviews/review-uapi-mdc-03.md` (round 1).
- Reviewer independently verified by file content (all touched files are
  untracked in the repo's pre-existing dirty state): both parser tests assert
  `timestampUs` present + `isIntegralNumber()` + exact µs value
  (1_498_793_709_153_000L trades / 1_711_756_800_080_000L bookTicker ==
  fixture times); payload still exactly 5 Strings with per-element
  `isTextual()` checks; `SeriesIntegrityValidatorsTest.payloadFieldOf` skips
  `_id`+`timestampUs` mirroring production. Deviation accepted:
  `ArchiveContentValidator.seriesDocumentKind` (lines 694-703) skips
  `timestampUs` — required because `seriesDocumentContentMismatchForEvery-
  ShippedKind` asserts `getDocumentKind()==payloadField`; verified
  `documentKind` is report/log-only (repair paths use only
  id/correctedDocument/mismatchType — IntegrityProcessing:934-957,
  GenericSeriesIntegrityValidator:278-296), no other "first field after _id"
  assumption exists (grep), and `storedDocumentMatches` still compares
  `timestampUs` (missing/corrupt field → mismatch → repair). Reviewer ran
  `mvn -B -ntp -f market-data-collector/pom.xml clean verify` → BUILD
  SUCCESS, Tests run: 108, Failures: 0; dev-tests classpath runner →
  `ALL_MDC_DEV_TESTS_OK` (exit 0). Non-blocking: production file exceeds
  declared `touches` — keep it in its own commit at publication.
- Reviewer note: independent review started; verifying test assertions,
  the `ArchiveContentValidator.seriesDocumentKind` deviation, FULL-integrity
  timestampUs comparison, and re-running `mvn verify` + dev-tests.
- Agent note: implementer subagent updating parser tests to pin the stored-shape
  contract (top-level numeric `timestampUs`) and running full MDC verification.
  Branch main-dev, no commits, existing dirty state untouched.

### sdk-03 — APPROVED (2026-12-22)

- Verdict: APPROVED — see `reviews/review-sdk-03.md` (round 1).
- Reviewer independently ran `bash tools/docs/check-docs.sh` → `docs checks: OK`
  (markdownlint 0/156, links OK w/ 1 pre-existing frozen-docs violation, mermaid
  OK, freshness OK) and `mvn -B -ntp -f infra-plane-integration-sdk/pom.xml test`
  → Tests run: 109, Failures: 0, Errors: 0 — CHANGELOG test-count claim
  confirmed. Verified endpoint constants, builder/adapter signatures,
  request/response field names against infra-plane `TimeRange*` models and
  `UniversalScanCursor` (Base64-url `"<lastTimeUs>:<lastId>"`), 10000 clamp
  correctly attributed server-side (no SDK overclaim), transport-boundary
  caveat matches api-and-security.md §9, footers accurate. Docs-only step;
  no commits; pre-existing `AGENTS.md` dirty state untouched.

### sdk-03 — REVIEWING (2026-12-22)

- Reviewer note: independent review started; verifying CHANGELOG/docs claims
  against landed SDK code, test count, footers, docs gate.

### sdk-03 — IMPLEMENTED (2026-12-21)

- Agent note: implementer subagent documenting the landed sdk-01/sdk-02 additions
  in the infra-plane-integration-sdk repo (branch main-dev, no commits):
  CHANGELOG Unreleased entry + `docs/api/components/` pages
  (InfraPlaneAdapter, RequestBuilders, EndPointModule) with freshness footers.
  Claims verified against EndPointModule/AnyDataRequestsBuilder/InfraPlaneAdapter
  and infra-plane `TimeRange*Page` models.
- Completion note (2026-12-22): uapi-mdc-03 IMPLEMENTED.
- Files changed (market-data-collector repo, branch main-dev, no commits):
  `market-data-collector/src/test/java/io/github/dp3510/market_data_collector/tools/parsers/TradesJsonParserTest.java`
  — `toDocumentBuildsContractShape` now asserts `document.get("timestampUs")`
  is present, `isIntegralNumber()`, and `asLong()==1_498_793_709_153_000L`
  (the fixture tradeTime); the `trade` payload assertions (exactly 5 String
  elements, fixed order) unchanged; class-header comment updated.
  `.../tools/parsers/BookTickerJsonParserTest.java` — `buildsContractDocument`
  asserts `timestampUs` present, integral, `asLong()==1_711_756_800_080_000L`
  (the fixture transactionTime); header comment updated.
  `.../processing/series/integrity/SeriesIntegrityValidatorsTest.java` —
  `payloadFieldOf` now skips `timestampUs` in addition to `_id` (see
  deviation below); COUNT-level integrity assertions untouched and passing.
  `.../processing/ArchiveContentValidator.java` — PRODUCTION fix required by
  verification (see deviation): `seriesDocumentKind` now skips `timestampUs`
  so `DocMismatch.documentKind` stays the payload field name
  (`trade`/`bookTicker`), not the new metadata field.
- Deviation (recorded, plan-sanctioned "update if a test asserts doc shape"):
  the new top-level `timestampUs` sits between `_id` and the payload array in
  document property order, so both the test helper `payloadFieldOf` and the
  production helper `seriesDocumentKind` ("first field after _id") resolved
  `timestampUs` as the payload/kind. First `mvn verify` run failed
  `seriesDocumentContentMismatchForEveryShippedKind` with
  `expected: <bookTicker> but was: <timestampUs>`. Fixed BOTH helpers to skip
  the metadata field; `storedDocumentMatches` already compares `timestampUs`
  by text like every other field, so FULL-level integrity still detects a
  missing/corrupted timestampUs as a content mismatch — intended behavior.
  documentKind is report/log-only (no repair-path consumer branches on it).
  No dev_tests assert trades/bookTicker doc shape (grep-verified; only
  bookDepth shape and COUNT-level checks exist) — unchanged.
- Verification evidence:
  1. `cd /home/main/Projects/Repositories/own/apps/market-data-collector &&
     mvn -B -ntp -f market-data-collector/pom.xml clean verify` →
     BUILD SUCCESS, Tests run: 108, Failures: 0, Errors: 0, Skipped: 0
     (8.3s; note: repo-root has no pom, the -f path is required).
  2. Dev-tests: `cd market-data-collector && mvn -q clean compile &&
     mvn -q dependency:build-classpath -Dmdep.outputFile=/tmp/mdc-cp.txt &&
     java -cp "target/classes:$(cat /tmp/mdc-cp.txt)"
     io.github.dp3510.market_data_collector.dev_tests.RunAllDevTests` →
     ends `ALL_MDC_DEV_TESTS_OK` (exit 0).
- Ready for independent review.
- IMPLEMENTED: files changed in infra-plane-integration-sdk repo (branch
  main-dev, no commits, pre-existing dirty `AGENTS.md` untouched):
  `CHANGELOG.md` (+Unreleased `### Added` entry for the two universal
  time-range scan endpoints — EndPointModule constants
  `UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT`/`UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT`,
  `AnyDataRequestsBuilder.fetchIdsByTimeRange`/`fetchDocsByTimeRange` POST
  builders, `InfraPlaneAdapter.fetchIdsByTimeRange`/`fetchDocsByTimeRange`
  returning `ProcessingResult<JsonNode>`, READ-permission note, request body
  `{timeField,fromInclusive,toExclusive,limit?,cursor?}`, page responses
  `{ids|documents,nextCursor,hasMore}`, limit clamp 10000, opaque cursor,
  transport-boundary caveat, six contract tests, suite total 109 tests),
  `docs/api/components/InfraPlaneAdapter.md` (+2 contract signatures, new
  "Time-range scan methods" section with request/response contract, cursor
  opacity, page ceiling and HTTP-4xx/5xx boundary caveat; footer →
  2026-12-21), `docs/api/components/RequestBuilders.md` (+2 builder methods in
  signature block, scan-endpoint note linking the adapter page; footer →
  2026-12-21), `docs/api/components/EndPointModule.md` (+2 constants in the
  contract block and universal group row; footer → 2026-12-21).
- Claims verified against source: `EndPointModule.java:33-34`,
  `AnyDataRequestsBuilder.java:122-166`, `InfraPlaneAdapter.java:291-341`;
  response field names cross-checked against infra-plane
  `TimeRangeIdsPage`/`TimeRangeDocumentsPage` (`ids|documents`, `nextCursor`,
  `hasMore`). `docs/api/interfaces.md` checked — no SDK `Lx*Int` surface
  changed, not touched. `docs/api/README.md`/`components/README.md` indexes
  list pages, not methods — not touched.
- Verification: `cd /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk
  && bash tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint 0
  issues / 156 files, links OK with 1 pre-existing known violation, mermaid
  OK, freshness OK). `git diff --check` clean. `mvn -B -ntp
  -f infra-plane-integration-sdk/pom.xml test` → Tests run: 109, Failures: 0,
  Errors: 0 (count recorded in CHANGELOG).
- Deviations: none. Note: infra-plane server-side scan endpoints (ip-05) are
  not yet landed in `apps/infra-plane`; the SDK docs describe the SDK surface
  and the agreed wire contract it emits — accurate for this repo.
- Ready for independent review.

### uapi-fe-02 — APPROVED (2026-12-21)

- Verdict: APPROVED — see `reviews/review-uapi-fe-02.md` (round 1).
- Reviewer independently verified by file content (touched files are untracked
  `??` in the repo's pre-existing dirty state): fake `fetchIdsByTimeRange`
  (InMemoryInfrastructureGateway.java:416-546) mirrors api-and-security.md
  §3-§4 — [from,to) bounds, numeric-only timeField, (timeField,_id) ordering,
  strictly-after cursor resume with first-colon split, limit default 1000 /
  <1 reject / >10000 clamp, limit+1-equivalent hasMore probe, nextCursor = last
  RETURNED id and null iff !hasMore, failure flag + call log. All 8
  EventKeyedSeriesDataLoaderTest cases assert real behavior incl. error
  propagation (status+message verbatim via AbstractSeriesDataLoader.java:201),
  mid-scan interruption → WARNING (:196-197), disabled skip before any gateway
  call (:340-345 + call-log assertion), [start,end) post-filter + sort.
  Reviewer ran `cd feature-engine/feature-engine && mvn -B -ntp clean verify`
  → BUILD SUCCESS, Tests run: 698, Failures: 0 (EventKeyed 8/8,
  SeriesDataLoaderTest 8/8). Branch main-dev, no commits. Non-blocking
  observations recorded in the verdict file (plain-text fake cursor permitted
  by consumer-contract §4.3; fake skips server-side timeField regex validation;
  untracked files preclude git-diff verification).
- state: APPROVED

### uapi-fe-02 — IMPLEMENTING (2026-12-22)

- Agent note: implementer subagent adding `fetchIdsByTimeRange` to
  `InMemoryInfrastructureGateway` (contract-faithful paging fake) plus JUnit
  coverage for scan paging, empty-range success, error propagation,
  mid-scan interruption and disabled clean-skip. The pre-fe-02
  `SeriesDataLoaderTest.eventKeyedSeriesReportCleanWarningSkips` assertion is
  updated because the fake now answers the scan (empty store → success empty,
  not the transitional WARNING). feature-engine repo, branch main-dev, no
  commits, existing dirty state untouched.
- state: IMPLEMENTING

### uapi-mdc-04 — APPROVED (2026-12-21, round 2)

- Verdict: APPROVED — see `reviews/review-uapi-mdc-04-r2.md` (round 2,
  focused re-review of the round-1 delta).
- Reviewer verified by full file read:
  `market-data-collector/notes/stored-document-contract.md` lines 143 and
  147 now read `{_id: tradeId, timestampUs: <µs int64>, trade: [...]}` and
  `{_id: updateId, timestampUs: <µs int64>, bookTicker: [...]}` with the
  correct duplicated positional time element (`trade[3]`/`tradeTimeUs`,
  `bookTicker[4]`/`transactionTimeUs`) and a trailing clause citing
  binance-archive-series-contract.md §10 amendment A-1. COUNT-level
  validation text (lines 153-159) unchanged. Reviewer re-ran
  `bash tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint 0/121,
  links OK, mermaid OK, freshness OK 0 warnings). Reviewer sweep
  (`timestampUs` + `{_id: tradeId|updateId}` / `"trade": [` / `"bookTicker":
  [` patterns, excluding frozen `docs/2.0.0/`) found no remaining
  stored-shape description missing `timestampUs` — every hit already carries
  the field. No blocking findings; no further review pass required.

### uapi-mdc-04 — CHANGES_REQUESTED (2026-12-21)

- Verdict: CHANGES_REQUESTED — see `reviews/review-uapi-mdc-04.md` (round 1).
- Reviewer independently verified: data-models.md trade/bookTicker examples
  carry `"timestampUs": <integer>` in landed field order with accurate
  duplication prose (matches TradesJsonParser.java:88 /
  BookTickerJsonParser.java:80, `long` getters → JSON integer); footer
  2026-12-21 correct; reviewer re-ran `bash tools/docs/check-docs.sh` →
  `docs checks: OK`. Blocking finding: implementer's sweep claim is wrong —
  `market-data-collector/notes/stored-document-contract.md` lines 143/147
  "Stored document shapes validated" table still shows trades/bookTicker
  shapes WITHOUT `timestampUs`. Requested: update the two rows (or add a
  note citing amendment A-1); re-review after fix.

### uapi-mdc-04 — IMPLEMENTED (2026-12-21)

- Agent note: implementer subagent syncing evergreen docs in
  market-data-collector for the landed `timestampUs` field. Grep shows the
  only committable doc page showing stored trade/bookTicker JSON is
  `docs/service/data-models.md` (the contract note was already amended by
  uapi-mdc-01; frozen `docs/2.0.0/` snapshots exempt and contain no such
  examples). market-data-collector repo, branch main-dev, no commits,
  existing dirty state untouched.
- Completion note (2026-12-21): files changed —
  `docs/service/data-models.md` only. "Stored trade document" and "Stored
  bookTicker document" JSON examples now include `"timestampUs": <integer>`
  between `_id` and the payload array, matching the landed field order
  (`TradesJsonParser.java:88`, `BookTickerJsonParser.java:80` — Jackson
  `put(String,long)` → BSON long); section prose explains `timestampUs` is
  the top-level numeric query field duplicating `trade[3]`/`bookTicker[4]`
  for indexed range scans (contract §10 amendment A-1). Footer kept at
  `2.0.0-beta-01 — 2026-12-21` (real system date; a 2026-12-22 draft was
  reverted after the freshness lint warned "date is in the future").
- Sweep evidence: repo-wide grep for `"trade":`/`"bookTicker":` JSON
  examples under `docs/` + `README.md` + `notes/` found only
  `docs/service/data-models.md` and the already-amended
  `notes/binance-archive-series-contract.md`; `notes/stored-document-contract.md`
  has no trade/bookTicker shape examples; `README.md` shows no stored-doc
  JSON. No other page touched.
- Verification: `cd /home/main/Projects/Repositories/own/apps/market-data-collector
  && bash tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint
  0 issues / 121 files, links OK, mermaid OK, freshness OK 0 warnings).
- Deviations: none. No commits, no branch ops; pre-existing dirty state
  untouched.
- Ready for independent review.
- Review round 1: CHANGES_REQUESTED — `reviews/review-uapi-mdc-04.md`. One
  blocking finding: `notes/stored-document-contract.md` "Stored document
  shapes validated" table rows for `trades`/`book_ticker` omitted
  `timestampUs` (my earlier sweep only grepped for JSON-key syntax `"trade":`,
  missing the table's inline shape summaries).
- Fix cycle (2026-12-21): updated
  `market-data-collector/notes/stored-document-contract.md` lines 143 and
  147 — the `trades` and `book_ticker` shape-summary cells now read
  `{_id: tradeId, timestampUs: <µs int64>, trade: [...]}` and
  `{_id: updateId, timestampUs: <µs int64>, bookTicker: [...]}` with a
  trailing clause citing binance-archive-series-contract.md §10 amendment
  A-1. COUNT-level validation text (lines 150-164) untouched — content is
  still never compared for these series. Re-ran
  `cd market-data-collector && bash tools/docs/check-docs.sh` →
  `docs checks: OK` (markdownlint 0 issues / 121 files, links OK, mermaid
  OK, freshness OK 0 warnings). No commits; ready for re-review.

### ip-06 — APPROVED (2026-12-21)

- Verdict: APPROVED — see `reviews/review-ip-06.md` (round 1).
- Reviewer independently ran `mvn -B -ntp -f infra-plane/pom.xml test` →
  BUILD SUCCESS, Tests run: 227, Failures: 0, Errors: 0, Skipped: 0 (matches
  implementer claim). Verified additive-only diff vs HEAD: `first()` falls
  back to legacy `findResult` when `findResults` empty (identical), `into()`
  is a no-op populate with only `findResult` set (identical), fluent methods
  self-return unchanged; `setFindResults`/`setIndexCreationFailure`/
  `clearRecordings`/`RecordedFindCall`/`RecordedIndexSpec`/`MongoCursor`
  proxy all present and cover the ip-03 scan call shape
  (`find→sort→limit→projection→into`, `createIndex`). synchronizedList +
  defensive-copy claims verified in code. No blocking findings; minor
  non-blocking observations recorded in the verdict file.

### ip-06 — IMPLEMENTED (2026-12-22)

- Agent note: implementer subagent extending
  `infra-plane/src/test/java/io/github/dp3510/infra_plane/repositories/RepositoryTestFakes.java`
  for the ip-07 scan tests. infra-plane repo, branch main-dev, no commits,
  existing dirty state (ip-01/ip-02 files) untouched.
- Files changed: `RepositoryTestFakes.java` only (purely additive — every
  existing public signature and fake behavior preserved).
- What was added:
  - `RecordingCollectionFactory.setFindResults(List<Document>)` — scripts the
    page that `into(target)` populates via `addAll`, `first()` returns the head
    of (falling back to the legacy single `findResult` when the list is empty),
    and `iterator()`/`cursor()` yield (snapshot; `findResults` wins over
    `findResult`, else singleton/empty as before).
  - `proxyFindIterable`/`proxyMongoCursor` — new `MongoCursor` proxy
    (`hasNext`/`next`/`tryNext`/`available`/`close`) so both the `MongoCursor
    iterator()` and the `Iterator` bridge return types of `MongoIterable`
    yield the scripted documents; `into()` now actually fills the target.
  - Query-shape capture: EVERY `find(...)` call on the collection proxy and
    every fluent/terminal call on the iterable (`filter`, `sort`, `limit`,
    `projection`, `skip`, `into`, `first`, `iterator`, `cursor`, ...) is
    recorded as `RecordedFindCall{collectionName, method, argument}`;
    `getArgumentJson()` serializes Bson args (filter/sort/projection) to
    extended JSON via `MongoClientSettings.getDefaultCodecRegistry()`.
    Fluent methods still self-return the proxy (unchanged chain semantics).
  - Index recording: `createIndex(Bson[, IndexOptions])` (all ClientSession
    overloads included via arg scan) and `createIndexes(List<IndexModel>)`
    record `RecordedIndexSpec{dataBaseName, collectionName, indexKeys
    (Bson), indexOptions}`; `getIndexKeysJson()` serializes keys to extended
    JSON; `createIndex` returns `createdIndexName` (default
    `"fake-created-index"`, settable) instead of the old null default.
  - Failure scripting: `setIndexCreationFailure(RuntimeException)` makes every
    createIndex/createIndexes throw AFTER the attempt is recorded (the
    ip-07 failure-never-cached retry test clears it); `clearRecordings()`
    resets find/index recordings without touching the getCollection call log
    or scripted results.
  - Thread-safety for the ip-07 concurrency test: `calls`, `findCalls`,
    `indexSpecs` are `Collections.synchronizedList`; getters return copies;
    `setFindResults` defensively copies. `FakeCollectionState` (private)
    shares the factory-level recording lists across every proxy a
    getCollection call yields.
- Verification:
  1. `cd /home/main/Projects/Repositories/own/apps/infra-plane &&
     mvn -B -ntp -f infra-plane/pom.xml test -Dtest='LazyCollectionResolutionTest,
     PerformanceConfigResetTest,ServicePermissionResolutionTest,MongoDBSetterTest'`
     → BUILD SUCCESS, Tests run: 35, Failures: 0, Errors: 0 (all existing
     fake consumers green).
  2. `cd /home/main/Projects/Repositories/own/apps/infra-plane &&
     mvn -B -ntp -f infra-plane/pom.xml test` → BUILD SUCCESS,
     Tests run: 227, Failures: 0, Errors: 0, Skipped: 0.
- Deviations: none functional. Notes for ip-07: `RepositoryTestFakes` is a
  helper, not a `*Test` class, so `-Dtest='*RepositoryTestFakes*'` matches
  nothing — the acceptance filter was adjusted to the real consumer test
  classes (all green, plus full suite). `iterator()`/`cursor()` now yield the
  scripted/singleton documents where the old fake always returned an empty
  iterator — no existing consumer iterates (repos use `first()`/`into()`),
  verified by grep; behavior for `first()`/`into()` with only `findResult`
  set is unchanged.
- Ready for independent review.

### ip-03 — APPROVED (2026-12-21)

- Verdict: APPROVED — see `reviews/review-ip-03.md` (round 1).
- Reviewer independently ran `mvn -B -ntp -f infra-plane/pom.xml clean
  compile -DskipTests` → BUILD SUCCESS (95 files) and verified
  `Sorts.compoundSort` absence in mongodb-driver-core 5.13.0 via javap
  (`orderBy` is the correct compound factory). Verified filter +
  strictly-after cursor predicate vs `(timeField,_id)` sort, pageSize+1
  probe → hasMore/nextCursor from last RETURNED doc, limit semantics
  (knob default / <1 ERROR / >10000 clamp), timeField validation
  (regex + `_id`/`..`/edge-dot rejections applied to filter, sort,
  projection AND index spec), success-only `ensuredScanIndexes` caching
  with EXCEPTION-on-failure and pinned benign-duplicate ensure semantic,
  `_id`+timeField ids projection (necessary deviation for cursor
  encoding), empty-page INFO, and full ProcessingResult discipline.
  Non-blocking observations recorded (index-key dot-collision inherited
  from §6 design; dead error() calls in already-approved ip-02 cursor
  codec; non-integer numeric truncation edge).

### ip-03 — IMPLEMENTED (2026-12-22)

- Agent note: implementer subagent adding `fetchIdsByTimeRange`/`fetchDocsByTimeRange`
  to `Universal_RepositoryInt` + `Universal_RepositoryImpl`. infra-plane repo,
  branch main-dev, no commits, existing dirty state (ip-01/ip-02/ip-06 files)
  untouched; no test files modified.
- Files changed:
  `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/interfaces/Universal_RepositoryInt.java`
  (+2 GET signatures `fetchIdsByTimeRange`/`fetchDocsByTimeRange` returning
  `ProcessingResult<TimeRangeIdsPage>`/`ProcessingResult<TimeRangeDocumentsPage>`,
  +3 model imports),
  `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Universal_RepositoryImpl.java`
  (+2 public methods delegating to ONE private core `scanByTimeRange(db, col,
  request, idsOnly)`; +`ensuredScanIndexes` `ConcurrentHashMap<String,Boolean>`;
  +`ensureScanIndex`, `extractTimeUs` helpers; imports for FindIterable/Bson/
  Filters(gte,lt,gt,and,or)/Sorts/Projections/Indexes/Pattern/ConcurrentHashMap
  and the 4 `models.universal` types).
- Implementation evidence (api-and-security.md §3-§6):
  - Filter = `and(gte(timeField,fromInclusive), lt(timeField,toExclusive))`
    plus, when a cursor decodes, `or(gt(timeField,lastTimeUs),
    and(eq(timeField,lastTimeUs), gt("_id",lastId)))` — the strictly-after
    `(timeField,_id)` resume predicate matching `UniversalScanCursor`
    semantics; sort `Sorts.orderBy(ascending(timeField), ascending("_id"))`;
    `limit(pageSize+1)` probe → `hasMore = fetched > pageSize`, first
    `pageSize` docs returned, `nextCursor` = `UniversalScanCursor.encode`
    of the LAST RETURNED doc's `(timeField,_id)` (null when `!hasMore`).
  - `pageSize = min(request.limit != null ? limit : performanceConfig()
    .getUniversalScanPageSize(), 10000)`; `limit < 1` → ERROR; `limit > 10000`
    clamps silently; `pageSize < 1` defensive ERROR (unreachable via knob,
    knob is build-validated >= 1).
  - Validation → clean `ProcessingResult.error(ERROR)`: null request,
    null/blank `timeField`, regex `^[A-Za-z_][A-Za-z0-9_.]*$` failure,
    `_id`/`..`/leading-or-trailing `.` rejection, null boxed `Long`
    `fromInclusive`/`toExclusive` (no silent epoch-0), `from > to` ERROR
    (equality yields an empty page, not an error), malformed cursor via
    `UniversalScanCursor.decode` error propagation.
  - Index ensure: `ensureScanIndex` keyed `db.collection.timeField`; on miss
    calls `collection.createIndex(Indexes.compoundIndex(ascending(timeField),
    ascending("_id")))` then caches TRUE. Pinned concurrency semantic:
    check-then-act with BENIGN DUPLICATE idempotent createIndex under racing
    first-access (same-spec create is a server-side no-op); failures NEVER
    cached — createIndex throw → `ProcessingResult.error(EXCEPTION)`, next
    call retries; scan never runs unindexed.
  - ids variant: same core with `idsOnly=true` →
    `Projections.include(timeField)` (`_id` always projected) → Documents
    mapped to `List<String>` ids into `TimeRangeIdsPage` reusing
    nextCursor/hasMore; docs variant returns `TimeRangeDocumentsPage`
    unprojected.
- Deviations:
  1. ids-variant projection is `_id` + `timeField`, not literally `_id` only —
     `nextCursor` must encode the last returned document's timeField value,
     which a `_id`-only projection cannot supply; documented in code comment.
     Still a two-field minimal projection.
  2. Sort built via `Sorts.orderBy(...)` — `Sorts.compoundSort` does not exist
     in mongodb-driver-core 5.13.0 (verified via javap); `orderBy(Bson...)`
     is the compound-sort factory. Plan text said `Sorts.compoundSort` loosely.
  3. `extractTimeUs` helper added to resolve possibly-dotted `timeField`
     paths down nested Documents for cursor encoding (`Document.get` does not
     traverse dots); returns null on non-numeric → ERROR result (data anomaly;
     matched docs are always numeric by the double range bound).
- Verification: `cd /home/main/Projects/Repositories/own/apps/infra-plane &&
  mvn -B -ntp -f infra-plane/pom.xml -DskipTests compile` → BUILD SUCCESS
  (95 source files, Java 21). `git diff --check` clean. No test files touched
  (ip-06/ip-07 own `src/test`); `RepositoryTestFakes.java` modifications are
  the other agent's in-flight work, untouched.
- Ready for independent review.

### uapi-fe-02 — IMPLEMENTED (2026-12-22)

- Agent note: implementer subagent completed the scan-paging fake and the
  loader unit tests; feature-engine repo, branch main-dev, no commits,
  existing dirty/untracked state untouched.
- Files changed (all under `feature-engine/feature-engine/src/test/java/io/github/dp3510/feature_engine/`):
  - `fakes/InMemoryInfrastructureGateway.java` — NEW override
    `fetchIdsByTimeRange(JsonNode,String,String)` mirroring
    api-and-security.md §3-§4: validates `{timeField,fromInclusive,toExclusive}`
    (missing/non-numeric → ERROR result, `from>to` → ERROR, `from==to` →
    natural empty page), `limit` defaults 1000 / rejects `<1` / clamps `>10000`
    to 10000, optional `cursor` decoded as `"<lastTimeUs>:<lastId>"` split on
    the FIRST `:` with malformed → ERROR; selects stored docs whose numeric
    `timeField` value ∈ `[from,to)` (missing/non-numeric field excluded),
    sorts by `(timeField,_id)` ascending, applies the strictly-after cursor
    resume predicate, fetches `limit+1` matches so `hasMore` reflects a real
    following document, returns `{ids,nextCursor,hasMore}` with `nextCursor`
    null exactly when `hasMore==false`; missing pair → existing
    `missingLocationResult`, injected failure flag → ERROR. Added
    `fetchIdsByTimeRangeFails` flag + setter (same pattern as the other
    per-method flags) and call-log entries
    `fetchIdsByTimeRange dataBase [...] collection [...] timeField [...] limit [...] cursor [...]`.
  - `EventKeyedSeriesDataLoaderTest.java` — NEW, 8 tests:
    `tradesCandidateIdsAccumulateAcrossMultipleScanPages` (5 docs, page
    size 2 → 3 scan pages + 3 fetch chunks 2/2/1, chronological output),
    `bookTickerLoadsThroughTimeRangeScanInChronologicalOrder` (out-of-order
    seed + doc without `timestampUs` invisible to scan),
    `emptyScanRangeReturnsCleanSuccessNotWarning` (all docs outside
    `[start,end)` → success INFO empty, scan called once, zero fetchDocsById),
    `scanGatewayErrorPropagatesAsLoaderError` (injected ERROR propagates
    status+message verbatim),
    `interruptionDuringScanPageReturnsWarning` (gateway subclass flips
    `MutableInterruptionState` inside the page fetch → WARNING),
    `disabledEventKeyedSeriesSkipsBeforeAnyScanCall` (absent db key →
    WARNING "disabled", zero scan/fetch calls via fake call log),
    `scanPostFilterAndChronologicalSortStillApply` (divergent `timestampUs`
    vs `trade[3]` proves scan orders by timestampUs while the pipeline
    post-filters `[start,end)` and sorts by parsed trade time → ids
    1,3,5,2),
    `scanPageHonorsRangeBoundsLimitTiebreakAndCursorResume` (direct fake
    calls: on-start included / on-end excluded / before-start excluded /
    missing+string timestampUs excluded, `(time,_id)` tiebreak, limit=2
    paging with verbatim cursor resume → `hasMore=false`/`nextCursor=null`,
    limit 20000 clamps to 10000 in the call log, malformed request → error
    not throw).
  - `SeriesDataLoaderTest.java` — `eventKeyedSeriesReportCleanWarningSkips`
    rewritten as `eventKeyedSeriesScanEmptyStoreSucceedsAndDisabledSkips`:
    provisioned-but-empty trades/bookTicker stores now return SUCCESS empty
    through one scan page each (the fake answers the scan, so the old
    WARNING expectation is obsolete per the step acceptance "empty range →
    success empty (NOT the old WARNING)"); the disabled bookTicker case still
    asserts WARNING "disabled" with zero additional scan calls.
- Verification:
  1. `cd /home/main/Projects/Repositories/own/apps/feature-engine &&
     mvn -B -ntp -f feature-engine/pom.xml test
     -Dtest='EventKeyedSeriesDataLoaderTest,SeriesDataLoaderTest'` →
     Tests run: 16, Failures: 0, Errors: 0, Skipped: 0; BUILD SUCCESS.
  2. `cd /home/main/Projects/Repositories/own/apps/feature-engine/feature-engine
     && mvn -B -ntp clean verify` → BUILD SUCCESS, Tests run: 698,
     Failures: 0, Errors: 0, Skipped: 0 (was 690 at uapi-fe-01; +8 new).
  3. `git diff --check` clean on touched files.
- Deviations: (1) added the `fetchIdsByTimeRangeFails` injection flag to the
  fake — required by the error-propagation acceptance case, consistent with
  the fake's existing per-method failure flags; (2) renamed/re-wrote the one
  pre-fe-02 test whose WARNING expectation the plan itself supersedes
  (acceptance: empty range → success empty); (3) fake cursor encoding is the
  plain `"<lastTimeUs>:<lastId>"` composite — explicitly permitted by
  consumer-contract §4.3 ("fakes may use any opaque cursor encoding");
  (4) `SeriesDataLoaderTest.java` is untracked (`??`) in the repo's
  pre-existing dirty state — edited in place, no git ops performed.
- Known pending (NOT this step): `dev_tests/fakes/PersistentFakeDocumentsGateway`
  and `NonRetainingScaleGateway` still inherit the transitional WARNING
  default and `SeriesDataLoaderDevTest` still asserts the event-keyed skip —
  owned by uapi-fe-03; `./scripts/run-dev-tests.sh` is expected to stay red
  on that assertion until fe-03 lands (surefire `clean verify` is green
  because `dev_tests` is excluded).
- Ready for independent review.

### uapi-fe-04 — APPROVED (2026-12-21)

- Verdict: APPROVED — see `reviews/review-uapi-fe-04.md` (round 1).
- Reviewer independently verified: override signature matches
  `UniversalDocumentsGatewayInt.fetchIdsByTimeRange(JsonNode,String,String)`
  → `ProcessingResult<JsonNode>` exactly; `git diff` on `InfraPlaneGateway.java`
  is purely additive (+24/−0, single hunk); pattern fidelity vs siblings
  (`checkBeforeProcessing` name, `validateDocumentArgs` coverage, adapter arg
  order, EXCEPTION mapping) confirmed line-by-line; SDK adapter method
  `InfraPlaneAdapter.fetchIdsByTimeRange` exists at lines 291-315 with matching
  signature; fe-01 helper field names need no alignment. Reviewer ran
  `cd feature-engine/feature-engine && mvn -B -ntp clean verify` → BUILD
  SUCCESS, Tests run: 698, Failures: 0 (compiling against the installed new
  SDK SNAPSHOT proves the method is in the jar). Live-e2e deferral ACCEPTED
  per the plan's manual/evidence-gated clause — curl evidence in STATUS.md
  proves auth+grant (existing endpoint HTTP 200) and that the 404 is purely
  "ip-05 not landed/deployed"; re-verification is a tracked follow-up for the
  orchestrator after ip-05 + redeploy. Branch main-dev, no commits.
  Non-blocking observations in the verdict file (incl. a transient
  testCompile collision with the concurrent uapi-fe-03 implementer, resolved
  on retry — not a defect of this step).

### uapi-fe-04 — IMPLEMENTED (2026-12-22)

- Agent note: implementer subagent for feature-engine repo (branch main-dev,
  no commits, existing dirty state untouched). Installed SDK SNAPSHOT
  (`mvn -B -ntp -f infra-plane-integration-sdk/pom.xml clean install` →
  BUILD SUCCESS) then added the `fetchIdsByTimeRange` override to
  `InfraPlaneGateway` delegating to
  `InfraPlaneAdapter.fetchIdsByTimeRange(JsonNode,String,String)` per
  sdk-surface.md §1.
- Files changed:
  `feature-engine/feature-engine/src/main/java/io/github/dp3510/feature_engine/tools/gateways/InfraPlaneGateway.java`
  (+`fetchIdsByTimeRange` override in the UNIVERSAL DOCUMENTS section after
  `removeDocsById`: `checkBeforeProcessing("fetchIdsByTimeRange")` →
  `validateDocumentArgs(request,"request",dataBaseName,collectionName)` →
  `adapter.fetchIdsByTimeRange(request, dataBaseName, collectionName)` →
  try/catch `ProcessingResult.error(EXCEPTION,
  "Exception while fetching document ids by time range through infra plane
  gateway.", e)`; section comment documents the request/page contract and
  opaque-cursor passthrough). NO other files touched.
- Field-name alignment check (plan's "possible one-place alignment"): NOT
  needed — the fe-01 helper
  (`AbstractSeriesDataLoader.scanCandidateDocumentIdsByTimeRange`) already
  emits `{timeField:"timestampUs", fromInclusive, toExclusive, limit,
  cursor?}` and consumes `{ids, nextCursor, hasMore}` verbatim per
  api-and-security.md §2-§3; SDK adapter signature
  `fetchIdsByTimeRange(JsonNode,String,String)` matches the
  `UniversalDocumentsGatewayInt` default exactly. Zero edits outside the
  gateway.
- Verification:
  1. SDK SNAPSHOT install:
     `cd /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk
     && mvn -B -ntp -f infra-plane-integration-sdk/pom.xml clean install`
     → BUILD SUCCESS (jar installed to ~/.m2).
  2. `cd /home/main/Projects/Repositories/own/apps/feature-engine/feature-engine
     && mvn -B -ntp clean verify` → BUILD SUCCESS, Tests run: 698,
     Failures: 0, Errors: 0, Skipped: 0 (compiled against the NEW SDK
     SNAPSHOT — the override calls the real adapter method, so a stale jar
     would have failed compilation).
- Live e2e check — DEFERRED (endpoint not yet deployed): infra-plane IS
  reachable over Tailscale (`https://infra-plane:50004`, service id
  `devin-service`); auth proven working via an existing endpoint:
  `POST /infra-plane/universal/fetch-many-by-id?dataBaseName=
  usdm_trades_archive_market_data&collectionName=btc_usdt` with
  Request-Maker-Id + Auth-Clear-Key → HTTP 200
  `{"success":true,"data":[],...}` (grant present, empty result).
  The new endpoint
  `POST /infra-plane/universal/fetch-ids-by-time-range?dataBaseName=
  usdm_trades_archive_market_data&collectionName=btc_usdt`
  body `{"timeField":"timestampUs","fromInclusive":0,"toExclusive":
  <now µs>,"limit":10}` → HTTP 404 Spring "Not Found" — expected: provider
  step ip-05 (controller + EndPointModule constants) has NOT landed yet
  (grep confirms no `fetch-ids-by-time-range` mapping in
  `Universal_Controller.java`; STATUS shows ip-07 still IMPLEMENTING) and
  the deployed infra-plane predates it. Live verification must be
  re-attempted after ip-05 lands and infra-plane is redeployed; the
  curl command above is the ready-made evidence procedure. Not a
  code/grant issue.
- Deviations: none. Ready for independent review; live-check re-run is a
  follow-up evidence task owned by the orchestrator once ip-05 + deployment
  exist.

### ip-04 — IMPLEMENTED (2026-12-22)

- Agent note: implementer subagent adding `fetchIdsByTimeRange`/
  `fetchDocsByTimeRange` to `Universal_Service` in the infra-plane repo,
  branch main-dev, no commits; other uncommitted work (ip-01..ip-03,
  ip-06) untouched.
- Files changed:
  `infra-plane/src/main/java/io/github/dp3510/infra_plane/services/Universal_Service.java`
  (+3 imports: `models.universal.TimeRangeScanRequest`, `TimeRangeIdsPage`,
  `TimeRangeDocumentsPage`; +2 methods appended at the end of the `// READ`
  section after `fetchManyById`).
- Implementation evidence (api-and-security.md §8):
  - `fetchIdsByTimeRange(requestMakerId, authHashKey, dataBaseName,
    collectionName, TimeRangeScanRequest)` →
    `ProcessingResult<TimeRangeIdsPage>`;
    `fetchDocsByTimeRange(...)` → `ProcessingResult<TimeRangeDocumentsPage>`.
  - Both gate on
    `SecurityController.hasPermittionForActionInCollection(requestMakerId,
    authHashKey, dataBaseName, collectionName, Permissions_Model.READ)` —
    READ only, no new permission enum value.
  - Denial → `ProcessingResult.error(LogStatus.SECURITY, "Access denied.")`;
    repo call returns its `ProcessingResult` directly; try/catch →
    `ProcessingResult.error(LogStatus.EXCEPTION, "Exception while fetching
    ids/documents by time range", e)` — identical structure to
    `fetchManyById` (`Universal_Service.java` READ section). No auth-hash
    handling in the service (controller pre-hashes per §8); no validation
    added at service layer (repo validates).
- Verification:
  `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp
  -f infra-plane/pom.xml -DskipTests compile` → BUILD SUCCESS (95 source
  files, Java 21, 3.6s).
- Deviations: none. Service injects concrete `Universal_RepositoryImpl`
  (existing convention per api-and-security.md §5 F7 correction); the
  `Universal_RepositoryInt` additions remain consistent-only.
- Ready for independent review.

### ip-04 — APPROVED (2026-12-21)

- Verdict: APPROVED — see `reviews/review-ip-04.md` (round 1).
- Reviewer independently ran `mvn -B -ntp -f infra-plane/pom.xml clean
  compile -DskipTests` → BUILD SUCCESS and `git diff --check` → clean.
  Verified both methods gate on `Permissions_Model.READ` via
  `SecurityController.hasPermittionForActionInCollection`, denial →
  `LogStatus.SECURITY` "Access denied." (byte-identical to `fetchManyById`),
  repo `ProcessingResult` propagated, catch-all → `LogStatus.EXCEPTION`,
  signature `(requestMakerId, authHashKey, dataBaseName, collectionName,
  TimeRangeScanRequest)` mirrors `fetchManyById` and matches the ip-03 repo
  impl signatures, no auth-hash/validation duplication at service layer
  (§8), `// READ` section placement, style conformance, no commits.
  Non-blocking observations recorded (concrete-repo injection is the
  documented convention; service error messages lack db/collection
  context, same as siblings).

### ip-07 — APPROVED (2026-12-21)

- Verdict: APPROVED — see `reviews/review-ip-07.md` (round 1).
- Reviewer independently read all 727 lines / 29 tests and re-ran:
  `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='UniversalScanRepositoryTest'`
  → Tests run: 29, Failures: 0; full `mvn -B -ntp -f infra-plane/pom.xml test`
  → Tests run: 270, Failures: 0 (227 baseline + 29 ip-07 + 14 ip-08
  `UniversalServiceScanTest` landing concurrently). Verified every claimed
  branch exists with real assertions (structural BSON filter/sort/limit/
  projection checks, decoded-cursor round-trips, recorded index specs),
  the 8-thread CountDownLatch race test asserts correct results + pinned
  at-least-once `createIndex` semantic (1..8 attempts), and failure-never-
  cached retry is proven by spec counts. Flagged `error(getLog())`
  EXCEPTION→ERROR downgrade adjudicated ACCEPTABLE: it is the universal
  repo idiom (~30 sites incl. every sibling op in the same file), core has
  no status-preserving propagate overload, the inner status is still
  emitted at construction, and contract §9 governs origin statuses — ip-03
  was already approved with this code. Non-blocking observations recorded
  (residual empty-`_id` encode-propagation branch; unpinned message text in
  one validation test; cosmetic FQN). No commits; only the new test file
  touched by this step.
- Agent note (implementer, earlier): implementer subagent writing the
  repository scan test class(es) under `src/test/.../repositories/` against
  the approved ip-03 impl and the ip-06 `RepositoryTestFakes`.

### ip-05 — IMPLEMENTED (2026-12-22)

- Agent note: implementer subagent adding `UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT`
  / `UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT` to `EndPointModule` and two
  `@PostMapping` endpoints to `Universal_Controller` under `/infra-plane/universal`
  per api-and-security.md §1/§8. infra-plane repo, branch main-dev, no commits,
  existing dirty state (ip-01..ip-04, ip-06, ip-07 in-flight) untouched.
- Files changed:
  `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/EndPointModule.java`
  (+2 constants in the UNIVERSAL `// GET` block after
  `UNIVERSAL_FETCH_MANY_BY_ID_END_POINT`:
  `UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT = "/fetch-ids-by-time-range"`,
  `UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT = "/fetch-docs-by-time-range"` —
  byte-identical to the landed SDK constants in
  `infra-plane-integration-sdk/.../modules/EndPointModule.java:33-34`),
  `infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/Universal_Controller.java`
  (+3 `models.universal` imports under `// own`; +2 `@PostMapping` methods in
  the `// READ` section after `fetchManyById`, before `// WRITE`).
- Implementation evidence (api-and-security.md §1/§8):
  - `POST /infra-plane/universal/fetch-ids-by-time-range` →
    `fetchIdsByTimeRange(...)` returns `ProcessingResult<TimeRangeIdsPage>`;
    `POST /infra-plane/universal/fetch-docs-by-time-range` →
    `fetchDocsByTimeRange(...)` returns `ProcessingResult<TimeRangeDocumentsPage>`.
  - Both methods follow the `fetchManyById` pattern exactly:
    `@RequestHeader("Request-Maker-Id")` + `@RequestHeader("Auth-Clear-Key")`,
    `@RequestParam("dataBaseName")` + `@RequestParam("collectionName")`,
    `@RequestBody TimeRangeScanRequest` body binding;
    `AuthHashSupport.hashAuthClearKey` pre-hash with
    `ProcessingResult.error(authHashResult.getLog())` short-circuit BEFORE the
    service call on hash failure; service delegates to the ip-04
    `Universal_Service.fetchIdsByTimeRange`/`fetchDocsByTimeRange`
    (requestMakerId, authHashKey, dataBaseName, collectionName, request).
- Verification:
  `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp
  -f infra-plane/pom.xml -DskipTests compile` → BUILD SUCCESS (95 source
  files, Java 21, 3.2s). `git diff --check` clean.
- Deviations: none. No commits, no branch ops; other uncommitted work
  untouched.
- Ready for independent review.

### uapi-fe-03 — APPROVED (2026-12-22)

- Verdict: APPROVED — see `reviews/review-uapi-fe-03.md` (round 1).
- Reviewer independently verified by line-level diff of
  `dev_tests/fakes/TimeRangeIdScanSupport.java` against the approved
  `InMemoryInfrastructureGateway.fetchIdsByTimeRange` (InMemory…Gateway.java:416-546):
  identical [from,to) numeric-only filter, (timeField,_id) sort, first-colon
  cursor split, strictly-after resume, limit default 1000 / <1 reject /
  >10000 clamp, limit+1-equivalent hasMore, nextCursor = last returned doc and
  null iff !hasMore, EXCEPTION boundary. `PersistentDocumentStore.documents()`
  is a synchronized read-only snapshot safe under the store's deepCopy-on-write
  discipline. Both gateway overrides (`PersistentFakeDocumentsGateway:269-283`,
  `NonRetainingScaleGateway:430-447`) record calls, gate on `pairExists` →
  `missingLocationResult`, and delegate to the helper; diffs purely additive.
  Dev-test assertions are real: SeriesDataLoaderDevTest seeds 4 contract-shape
  trade docs, asserts exactly 2 scan pages over chunk ceiling 2, size==3
  (boundary doc at toExclusive excluded), timestampUs in the recorded request;
  MicrostructureStrategyDevTest asserts exactly 1 clean scan page on the
  empty-provisioned trades store, disabled bookTicker WARNING, PARSE-stage
  absent-series failure naming trades+bookTicker, zero persisted docs.
  Reviewer ran `./scripts/run-dev-tests.sh` → `ALL_DEV_TESTS_OK count=13`;
  `mvn -B -ntp clean verify` → BUILD SUCCESS, Tests run: 698, Failures: 0
  (one flaky `ProcessingParallelDispatchTest` interruption-timing failure on
  the first run — untouched committed test, green in isolation and on rerun;
  non-blocking note in the verdict file). No commits; branch main-dev.
- state: APPROVED

### uapi-fe-03 — IMPLEMENTING (2026-12-22)

- Agent note: implementer subagent adding `fetchIdsByTimeRange` to the two
  dev-test fakes (`PersistentFakeDocumentsGateway`, `NonRetainingScaleGateway`)
  via a shared contract-faithful scan helper plus a `PersistentDocumentStore`
  collection-view read, and updating `SeriesDataLoaderDevTest` /
  `MicrostructureStrategyDevTest` expectations off the event-keyed skip.
  feature-engine repo, branch main-dev, no commits, existing dirty state
  untouched.

### uapi-fe-05 — IMPLEMENTING (2026-12-21)

- Agent note: implementer subagent syncing evergreen docs in the
  feature-engine repo for the landed timestampUs bounded-scan path
  (uapi-fe-01..04 APPROVED): market-data-loading.md loader table + KNOWN
  GAP rewrite, strategies.md event-keyed wording, interfaces/strategies.md,
  integration-expectations.md check. Branch main-dev, no commits, existing
  dirty state untouched.
- Completion note (2026-12-22): ip-07 IMPLEMENTED.
- Files changed: `infra-plane/src/test/java/io/github/dp3510/infra_plane/repositories/UniversalScanRepositoryTest.java`
  (NEW, 29 tests — the only file touched by this step).
- Coverage map (every scan-core branch):
  - validation → ERROR: null request (both variants), null/empty timeField,
    invalid timeField paths (`_id`, `a..b`, `.leading`, `trailing.`, space,
    `$`, `-`), absent boxed-Long `fromInclusive`/`toExclusive` vs explicit 0
    accepted, `from > to`, `limit < 1` (0 and -5), absent limit → knob
    (registered module scan size 3 → driver limit 4), defensive
    `pageSize < 1` via hand-built module knob 0, malformed cursor (bad
    Base64-url + valid Base64-url without ':' shape), empty cursor = first
    page (no `$or` in filter).
  - query shape via `getFindCalls()`/`getArgumentJson()`/Bson→Document:
    filter `and(gte,lt)` bounds asserted structurally, compound sort
    `(timeField ASC,_id ASC)`, driver `limit = pageSize+1` (clamp 20000 →
    10001), ids-variant `projection {timestampUs:1}`, docs variant has NO
    projection call, cursor resume `$or`/`$gt`/`_id` predicate with the
    encoded time+id present in the filter.
  - paging: pageSize 2 + 3 scripted docs → 2 ids, hasMore, nextCursor
    decodes to the LAST RETURNED doc `(200,"id-b")` not the probe
    `(300,"id-c")`; 2 docs → hasMore false + null cursor; ids variant →
    `List<String>`; docs variant → `List<Document>`; empty page → INFO
    success empty.
  - dotted `timeField` `meta.ts` resolves nested value into the cursor;
    non-numeric terminal value and missing `_id` on the last returned doc
    → ERROR (extractTimeUs/lastId anomaly branches).
  - index ensure: once per (db,col,timeField) — repeat call no re-create,
    different timeField and different collection DO re-create; spec is
    compound `{timeField:1,_id:1}` with db/collection attribution;
    `setIndexCreationFailure` → failed result + failure NEVER cached
    (cleared failure → next call retries createIndex, third call hits the
    cache — exactly 2 recorded specs).
  - MANDATORY concurrency test: 8 threads gated on a CountDownLatch race
    the first scan on the same key → all succeed with correct ids; pinned
    semantic asserted as AT-LEAST-ONCE `createIndex` (1..8 recorded specs,
    benign duplicates allowed per api-and-security.md §6).
  - failure discipline: scripted factory error propagates; a throwing
    factory yields a ProcessingResult, never a thrown exception.
- Verification:
  1. `cd /home/main/Projects/Repositories/own/apps/infra-plane &&
     mvn -B -ntp -f infra-plane/pom.xml test -Dtest='UniversalScanRepositoryTest'`
     → BUILD SUCCESS, Tests run: 29, Failures: 0, Errors: 0.
  2. `cd /home/main/Projects/Repositories/own/apps/infra-plane &&
     mvn -B -ntp -f infra-plane/pom.xml test` → BUILD SUCCESS,
     Tests run: 256, Failures: 0, Errors: 0, Skipped: 0 (227 prior + 29 new).
- Observation for reviewer (NOT a test defect — landed ip-03 behavior,
  consistent with the repo's existing `ProcessingResult.error(getLog())`
  propagation idiom): inner failures re-wrapped via
  `ProcessingResult.error(x.getLog())` surface with LogStatus.ERROR, not
  the inner status — `ensureScanIndex`'s EXCEPTION is emitted as an
  EXCEPTION log line but the returned page result carries ERROR; likewise
  the ids variant re-wraps `scanByTimeRange`'s result so a docs-variant
  EXCEPTION (e.g. factory throw) reaches ids callers as ERROR while the
  docs variant preserves EXCEPTION. Tests assert the ACTUAL statuses with
  comments; flagged in case the orchestrator wants an ip-03 follow-up.
- Deviations: none from the step scope (test-only; no production edits,
  no commits, branch main-dev, other dirty state untouched).
- Ready for independent review.
- state: IMPLEMENTED
- Completion note (2026-12-21): docs synced to the landed
  `timestampUs` bounded-scan path (uapi-fe-01..04 APPROVED). Files changed
  (feature-engine repo, branch main-dev, no commits, pre-existing dirty
  state untouched):
  - `docs/api/components/market-data-loading.md` — pipeline paragraph now
    names the two candidate-id enumeration modes (grid vs bounded
    time-range scan); loader table rows for `TradesDataLoader`/`BookTickerDataLoader`
    no longer say "see gap"; the KNOWN GAP bullet is replaced by "Event-keyed
    series — `timestampUs` bounded scan" describing
    `scanCandidateDocumentIdsByTimeRange` (paged
    `UniversalDocumentsGatewayInt.fetchIdsByTimeRange` over
    `[rangeStartMicros,rangeEndMicros)` on `timestampUs`,
    `{timeField,fromInclusive,toExclusive,limit,cursor?}` with
    `limit <= FEATURE_ENGINE_MAX_IDS_PER_REQUEST`, opaque `nextCursor`
    passthrough, `hasMore==false` termination), the `InfraPlaneGateway` →
    SDK adapter delegation to
    `POST /infra-plane/universal/fetch-ids-by-time-range`, the WARNING
    clean-skip fallback of the interface default, and the unchanged
    absent-declared-series → WARNING compute-failure consequence for
    `microstructure-tier1-v1`.
  - `docs/service/strategies.md` — warm-up paragraph now reads "disabled
    series — and event-keyed series whose `timestampUs` bounded scan is
    unsupported or interrupted"; the operational-consequence paragraph no
    longer claims microstructure "cannot complete a day at all" — it now
    requires the event-keyed series enabled and reachable through the
    scan.
  - `docs/api/interfaces/strategies.md` — `SeriesDataLoaderInt<T>` row
    mentions the `timestampUs` bounded scan for event-keyed series.
  - `expl/downstream/integration-expectations.md` — added the
    `fetchIdsByTimeRange` row to the SDK-call endpoint table and named
    archive-series reads + the id scan in the exercising paragraph.
- Footers: all three touched `docs/` pages already carried
  `**Last verified:** 2.0.0-beta-01 — 2026-12-21` (real system date) —
  accurate, kept. `expl/` pages carry no freshness-footer convention.
- Verification: `cd /home/main/Projects/Repositories/own/apps/feature-engine
  && bash tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint 0
  issues / 112 files, links OK, mermaid OK, freshness OK 0 warnings).
- Sweep evidence: repo-wide grep for `event-keyed|bounded scan|KNOWN GAP`
  across `docs/`, `expl/`, `README.md` — remaining hits are the updated
  accurate descriptions only; frozen `docs/1.5.1`/`docs/2.0.0` snapshots
  untouched.
- Deviations: none. integration-expectations.md did not reference the gap
  but its endpoint table now documents the SDK call FE actually makes —
  within the step's declared touches. No commits, no branch ops.
- Ready for independent review.
- state: APPROVED
- Reviewer note: independent review started 2026-12-22; verifying doc claims
  against landed scan code (AbstractSeriesDataLoader, loaders, gateway,
  interface default), sweeping for stale event-keyed wording, re-running
  docs gate, checking footers and file scope.

### uapi-fe-05 — APPROVED (2026-12-21)

- Verdict: APPROVED — see `reviews/review-uapi-fe-05.md` (round 1).
- Reviewer independently verified every doc claim against landed code:
  `AbstractSeriesDataLoader.scanCandidateDocumentIdsByTimeRange`
  (:154-234) request shape `{timeField,fromInclusive,toExclusive,limit,
  cursor?}` over `[rangeStartMicros,rangeEndMicros)`, `limit =
  maxIdsPerRequest` (= `FEATURE_ENGINE_MAX_IDS_PER_REQUEST` via
  `SeriesLoaderRegistry.build`/`L2ModuleSetter:316`), verbatim `nextCursor`
  passthrough, `hasMore==false` termination, WARNING interruption and
  verbatim gateway-error propagation; `TradesDataLoader:57`/
  `BookTickerDataLoader:57` pass `timeField="timestampUs"`;
  `InfraPlaneGateway:241-258` delegates to SDK adapter → POST
  `/infra-plane/universal/fetch-ids-by-time-range`; interface default
  WARNING clean-skip (`UniversalDocumentsGatewayInt:78-83`);
  `MicrostructureSeriesExec:196-197` WARNING on absent declared series
  (`trades`+`bookTicker` declared at :85-88).
- Reviewer-produced verification: `bash tools/docs/check-docs.sh` →
  `docs checks: OK` (markdownlint 0/112, links/mermaid/freshness OK);
  reviewer sweeps for `event-keyed|bounded scan|KNOWN GAP|cannot.*trade|
  bookTicker` and `gap|cannot load|unloadable|not loadable` over
  `docs/`+`expl/`+`README.md` (frozen `docs/1.5.1`,`docs/2.0.0` exempt) →
  only accurate updated descriptions remain, zero `KNOWN GAP` outside
  frozen snapshots. Footers `2.0.0-beta-01 — 2026-12-21` accurate;
  `expl/` has no footer convention. mtime check: only the 4 declared files
  touched in the step's batch; branch main-dev, no commits.
- Non-blocking observations in the verdict file (server-side 10000 clamp
  correctly omitted; STATUS.md log-date drift 2026-12-22 vs system
  2026-12-21; integration-expectations row was proactive but in-scope).

### uapi-fe-03 — IMPLEMENTED (2026-12-22)

- Agent note: implementer subagent completed the dev-test fake scan and the
  dev-test expectation updates; feature-engine repo, branch main-dev, no
  commits, existing dirty/untracked state untouched.
- Files changed (all under `feature-engine/feature-engine/src/test/java/io/github/dp3510/feature_engine/dev_tests/`):
  - `fakes/TimeRangeIdScanSupport.java` — NEW shared static helper holding the
    contract-faithful scan semantics once: request validation
    (`timeField` textual non-blank, numeric `fromInclusive`/`toExclusive`,
    `from > to` rejected, `limit` default 1000 / `<1` rejected / `>10000`
    clamped, `cursor` optional), numeric `timeField` value ∈ `[from,to)`
    selection (missing/non-numeric field excluded), `(timeField,_id)`
    ascending sort, strictly-after cursor resume on the first-`:` split
    `"<lastTimeUs>:<lastId>"` composite, limit+1-equivalent `hasMore` probe,
    `{ids,nextCursor,hasMore}` page with `nextCursor` null iff `!hasMore` —
    a verbatim mirror of `InMemoryInfrastructureGateway.fetchIdsByTimeRange`
    (fakes/InMemoryInfrastructureGateway.java:416-546) per consumer-contract
    §4.3 (plain-text cursor explicitly permitted).
  - `fakes/PersistentDocumentStore.java` — NEW `documents(dataBaseName,
    collectionName)` read returning the store-owned document view (empty
    list for absent pair) for the scan; documented read-only/immutable.
  - `fakes/PersistentFakeDocumentsGateway.java` — NEW
    `fetchIdsByTimeRange` override: records
    `fetchIdsByTimeRange dataBase [...] collection [...] request [<json>]`,
    missing pair → existing `missingLocationResult`, delegates to
    `TimeRangeIdScanSupport`.
  - `fakes/NonRetainingScaleGateway.java` — NEW `fetchIdsByTimeRange`
    override: `recordUniversalEvent(..., count [1])` (one page per call),
    missing pair → `missingLocationResult`, delegates to
    `TimeRangeIdScanSupport` over retained store documents only — lazily
    synthesized agg-trade docs and id-only feature markers carry no
    scannable payload and stay invisible (documented in the method
    comment).
  - `SeriesDataLoaderDevTest.java` — the event-keyed skip assertion replaced
    by a real load: provisions `spot-trades-db`/`btc_usdt` and seeds four
    contract-shape trade docs (`_id` tradeId, numeric `timestampUs`,
    `trade` 5-element String payload duplicating the time at `trade[3]`);
    three in-range docs over the registry's fetch chunk ceiling of 2 page
    the scan twice (`countCalls("fetchIdsByTimeRange") == +2`), asserts
    success + 3 documents + a scan call carrying `timestampUs`; one
    boundary doc at exactly `toExclusive` stays invisible. New
    `buildTradeDocument` helper; class header updated.
  - `MicrostructureStrategyDevTest.java` — `seedRawDocuments` now
    provisions `usdm-trades-db`/`btc_usdt` EMPTY so the trades bounded
    scan answers a clean empty-success page (exactly 1 scan call asserted)
    while bookTicker stays disabled (no `usdm_book_ticker_db_name` key) —
    both declared series land absent, the exec coverage gate still fails
    with typed PARSE naming `[trades, bookTicker]`, zero feature docs
    persisted; comments/summary/measurement (`e2e_scan_pages`) updated.
- Grep sweep: `event-keyed|bounded scan|fetchIdsByTimeRange|timestampUs`
  across `dev_tests/` — no other dev test asserts the event-keyed skip;
  the two dev_tests fakes' new overrides are dormant for all other dev
  tests (no other strategy declares trades/bookTicker through them).
- Verification:
  1. `cd feature-engine/feature-engine && ./scripts/run-dev-tests.sh` →
     `ALL_DEV_TESTS_OK count=13` (exit 0); `SERIES_DATA_LOADER_DEV_TEST_OK`
     and `MICROSTRUCTURE_STRATEGY_DEV_TEST_OK` with
     `e2e_failure_stage=PARSE`, `e2e_scan_pages=1`.
  2. `cd feature-engine/feature-engine && mvn -B -ntp clean verify` →
     BUILD SUCCESS, Tests run: 698, Failures: 0, Errors: 0, Skipped: 0.
- Deviations: (1) shared helper `TimeRangeIdScanSupport` chosen over
  duplicating ~120 scan lines in each fake — the plan's allowed option,
  consistent with the static-fixture pattern of
  `DeterministicMarketDataFixtureFactory`; (2) added
  `PersistentDocumentStore.documents(...)` as the collection read the
  helper scans (store previously exposed only per-id `fetch`/`ids`) —
  read-only view, callers must not mutate; (3) `MicrostructureStrategyDevTest`
  keeps absent-series coverage via empty-provisioned trades pair +
  disabled bookTicker rather than seeding real event docs — matches the
  step's "absent/disabled semantics remain covered" acceptance and keeps
  the typed PARSE failure deterministic; (4) needed one
  `mvn clean test-compile` during verification because incremental
  test-compile served a stale `MicrostructureStrategyDevTest.class`
  (old "stay unloadable" strings) on the first dev-test run — resolved by
  clean rebuild, no source issue; (5) `SeriesDataLoaderDevTest.java`,
  `MicrostructureStrategyDevTest.java` and the new helper are untracked
  (`??`) in the repo's pre-existing dirty state — edited in place, no git
  ops; `RunAllDevTests.java` `M` is pre-existing dirty state, untouched.
- Ready for independent review.

### ip-09 — APPROVED (2026-12-22)

- Verdict: APPROVED — see `reviews/review-ip-09.md`.
- Reviewer independently re-ran `bash tools/docs/check-docs.sh` →
  `docs checks: OK` (markdownlint 0/149, links OK, mermaid 16 blocks,
  freshness 50 scanned/29 exemptions). Verified endpoint count 39 via grep
  of controller mappings; contract block vs `Universal_Controller.java:93-120`
  and `TimeRangeScanRequest` fields; scan/index-ensure section vs
  `Universal_RepositoryImpl.java:453-630` (success-only cache, 10000 ceiling,
  never-unindexed, synchronous first-hit); knob name/default/`>=1` and exact
  builder line cites (`:44/:45` parse, `:58/:63` range checks); both envelope
  caveats per review-ip-07 adjudication; preset explicit values consistent
  with family convention; frozen `docs/2.0.0/` edits needed (new argument
  page linked from evergreen docs + falsified counts) with footer exemptions
  respected; test-count claims in guarantees-registry verified by `@Test`
  grep (29/10/7/7); mtime audit confirms ip-09 touched docs/expl/docker only —
  no production/test files, no commits, branch main-dev.
- Reviewer note: independent review started; sampling docs claims against

- Agent note: implementer subagent syncing infra-plane docs to the landed
  ip-01..ip-08 state (docs stage). Branch main-dev, no commits; in-flight
  code changes left untouched. Scope: endpoints.md, universal-repository.md,
  performance-module.md, configuration guide + reference, guarantees
  registry, expl/docker env surfaces, freshness footers, plus consistency
  fixes for claims the new endpoints/knob falsify (endpoint counts,
  "three knobs" phrasing, per-variable argument page).
- Completion note (2026-12-21): ip-09 IMPLEMENTED — docs synced to the
  landed ip-01..ip-08 code state; no commits, branch main-dev, all
  pre-existing dirty state (incl. `AGENTS.md` and the ip-* source/test
  changes) untouched.
- Files changed (docs/ expl/ docker/ surfaces only):
  - `docs/api/interfaces/endpoints.md` — endpoint count 37→39; +2 universal
    table rows; new "Time-range scan endpoints" subsection with the
    `TimeRangeScanRequest` field contract, page/cursor semantics, index
    ensure pointer, and BOTH boundary caveats (Spring `@RequestBody`
    deserialization → HTTP 4xx/5xx outside the envelope; the
    `ProcessingResult.error(x.getLog())` → `logStatus=ERROR` envelope
    downgrade per review-ip-07 adjudication).
  - `docs/api/components/universal-repository.md` — "ten"→"twelve"
    endpoints; new "Time-range scan — lazy index ensure" section: shared
    `scanByTimeRange` core, filter/sort/`pageSize+1` probe, cursor codec,
    pageSize = min(limit|`INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`=1000, 10000),
    validation matrix, `_id`+`timeField` ids projection, ensure semantics
    (success-only cache, failures retried, benign duplicate createIndex,
    never unindexed) and the documented limitations (unbounded
    caller-keyed cache, ~64-index cap → EXCEPTION, synchronous first-hit
    build, dropped index stays cached until restart).
  - `docs/api/components/performance-module.md` — 4th knob row
    (`UNIVERSAL_SCAN_PAGE_SIZE`, default 1000, >=1), "three"→"four",
    range-check wording, argument-page link.
  - `docs/api/interfaces/{README,repositories,services}.md` — 39-endpoint
    count; +2 contract rows each for the scan pair; footers bumped.
  - `docs/api/components/README.md` — universal-repository row mentions the
    scan; footer bumped.
  - `docs/guides/configuration.md` + `docs/reference/configuration/README.md`
    — infra-plane-owned variable count 17→18; `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`
    row with verified builder line cites (`:45` parse, `:63` range check;
    stale `:55` batch cite corrected to `:58`).
  - `docs/testing/guarantees-registry.md` — two new `covered` rows
    (scan contract, lazy index ensure) citing `UniversalScanRepositoryTest`
    (29 tests), `UniversalScanCursorTest` (10), `UniversalServiceScanTest`
    (7), `UniversalControllerScanTest` (7); authz/envelope/BSON-gap bullets
    amended honestly (scan paths covered, rest still partial); `$ iperf-stats`
    row now lists four knobs.
  - Consistency fixes for claims the change falsified:
    `docs/operations/terminal.md` (`$ iperf-stats` four knobs),
    `docs/architecture/module-orientation.md` (builder parse list),
    `docs/service/module-security.md` + `docs/service/saved-entities.md`
    (knob lists), `docs/reference/conventions/result-statuses.md`
    (builder line cites), `docs/guides/getting-started.md`,
    `docs/development/onboarding.md`, `docs/reference/README.md`,
    `docs/guides/integration/docker.md` (17→18 variable counts),
    frozen `docs/2.0.0/` tree: `usage/rest-api.md` (39 endpoints, universal
    12), `arguments/README.md` (+row), NEW per-variable page
    `arguments/infra-plane/INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE.md`,
    "three"→"four" in the three sibling argument pages.
  - `expl/environment/infra-plane-performance.env.example` + `expl/README.md`
    — commented knob; "three"→"four" knobs.
  - `docker/java-21/infra-plane-env/infra-plane.{env,filled.env}.example` —
    commented/set knob (`2000` in filled, matching the "every documented
    variable" contract); "three"→"four".
  - `docker/README.md` — `infra-plane.env` row lists the new knob.
  - `docker/{development,production-balanced,production-memory-bound}/
    app-env/infra-plane.{env,md}` — knob added with profile values
    (dev 500, balanced 2000 matching filled-example tuning, memory-bound
    500) + rationale rows; "three"→"four" phrasing.
  - `docker/env-presets/*/infra-plane.env` (9 presets) — knob added
    (2000 generic presets matching the filled example; performance preset
    5000 with corrected all-or-nothing comment); `docker/env-presets/README.md`
    + `docker/production-{balanced,memory-bound}/README.md` wording synced.
- Every touched evergreen `docs/` page carries
  `**Last verified:** 2.0.0-beta-01 — 2026-12-21`; frozen `docs/2.0.0/`
  pages have no footer requirement (exempt per check-freshness).
- Verification: `cd /home/main/Projects/Repositories/own/apps/infra-plane &&
  bash tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint 0 issues
  /149 files, links OK, mermaid OK 16 blocks, freshness OK 50 scanned /
  29 exemptions). `git diff --check` clean.
- Claims verified against landed code: `Universal_Controller.java:93-120`
  (both `@PostMapping` endpoints, `AuthHashSupport` short-circuit before
  service), `Universal_Service.java:103-137` (READ gate → repo, SECURITY
  denial, EXCEPTION wrap), `Universal_RepositoryImpl.java:453-630`
  (`scanByTimeRange`/`ensureScanIndex`/`extractTimeUs`,
  `UNIVERSAL_SCAN_PAGE_SIZE_CEILING=10000`, `TIME_FIELD_PATTERN`,
  success-only `ensuredScanIndexes`), `EndPointModule.java:73-74`
  (path constants), `InfraPlanePerformanceModule` (field/getter/ctor
  matrix), `InfraPlanePerformanceModuleBuilder.java:44-45,58-66`
  (parse + `<=0` all-or-nothing), `InfraPlanePerformanceStatsCommand.java:34`
  (`UNIVERSAL_SCAN_PAGE_SIZE` row).
- Deviations: none blocking. Scope note — beyond the plan's named files I
  also updated contract tables in `repositories.md`/`services.md`, the
  interfaces/components READMEs, `operations/terminal.md`,
  `architecture/module-orientation.md`, `service/{module-security,
  saved-entities}.md`, `reference/conventions/result-statuses.md`, several
  "17 variables" counts, the frozen `docs/2.0.0/` release-line pages, and
  the docker preset/app-env surfaces — all required to keep "docs describe
  what IS" truthful after the endpoint/knob additions. The 9 env-presets
  got explicit `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE=2000` values (matching
  the filled-example family they reference) rather than commented lines.
- Ready for independent review.

### verify — VERIFIED (2026-12-21)

- Agent note: implementer subagent ran the full cross-repo verification for the
  universal-api-expansion initiative. All 22 implementation/test/docs steps are
  APPROVED. Verification only — no files modified, no commits, no branch ops.
- Provider repos (acceptance commands, re-run by this step):
  1. `cd /home/main/Projects/Repositories/own/apps/infra-plane &&
     mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS,
     Tests run: 278, Failures: 0, Errors: 0, Skipped: 0 (95 main sources,
     45 test sources; includes ip-07 `UniversalScanRepositoryTest` 29 and
     ip-08 service/controller/perf coverage 37). Jar repackaged OK.
  2. `cd /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk
     && mvn -B -ntp -f infra-plane-integration-sdk/pom.xml clean verify` →
     BUILD SUCCESS, Tests run: 109, Failures: 0, Errors: 0, Skipped: 0
     (24 main sources; includes sdk-02 `RequestsBuilderContractTest` 19).
  3. `cd /home/main/Projects/Repositories/own/apps/infra-plane &&
     bash tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint
     0 issues /149 files, links OK, mermaid OK 16 blocks, freshness OK
     50 scanned /29 exemptions).
  4. `cd /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk
     && bash tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint
     0 issues /156 files, links OK with 1 pre-existing frozen-docs known
     violation, mermaid OK, freshness OK 87 scanned /36 exemptions).
- Consumer-repo sanity (optional re-runs, all green):
  5. `cd /home/main/Projects/Repositories/own/apps/feature-engine/feature-engine
     && mvn -B -ntp clean verify` → BUILD SUCCESS, Tests run: 698,
     Failures: 0, Errors: 0, Skipped: 0.
  6. `cd feature-engine/feature-engine && ./scripts/run-dev-tests.sh` →
     `ALL_DEV_TESTS_OK count=13` (exit 0), incl.
     `SERIES_DATA_LOADER_DEV_TEST_OK` and
     `MICROSTRUCTURE_STRATEGY_DEV_TEST_OK` (e2e_scan_pages=1).
  7. `cd /home/main/Projects/Repositories/own/apps/market-data-collector &&
     mvn -B -ntp -f market-data-collector/pom.xml clean verify` → BUILD
     SUCCESS, Tests run: 108, Failures: 0, Errors: 0, Skipped: 0.
  8. MDC dev-tests classpath runner (`RunAllDevTests`) →
     `ALL_MDC_DEV_TESTS_OK` (exit 0).
- Result: every provider and consumer check is green end-to-end. No failures,
  no deviations, no open blockers. The initiative's implementation is fully
  verified; remaining work is only the approved publication stage (split
  commits on `main-dev` branches per PLAN §12, on explicit user request).
