# PLAN — universal-api-expansion

- slug: universal-api-expansion
- created: 2026-12-21
- last-updated: 2026-12-21
- STATUS: DRAFT

## 1. Goal and outcome

Extend infra-plane's universal REST API and the infra-plane-integration-sdk with a
bounded, paged, time-range document scan so event-keyed series (`trades`,
`bookTicker`) become fetchable by QREnet consumers — one sentence: *"add a
security-gated, cursor-paged `fetch-*-by-time-range` primitive pair to the universal
API plus its SDK surface, backed by a new numeric `timestampUs` document field."*

## 2. Confirmed scope and non-goals

**In scope (this plan's ownership — API/provider side):**

- Two new universal endpoints: `POST /infra-plane/universal/fetch-ids-by-time-range`
  and `POST /infra-plane/universal/fetch-docs-by-time-range`.
- Request/response models, opaque cursor paging, bounded page sizes, lazy compound
  index ensure, `Permissions_Model.READ` gating, new perf knob
  `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`.
- SDK additions: `EndPointModule` constants, `AnyDataRequestsBuilder` methods,
  `InfraPlaneAdapter` methods, contract tests, CHANGELOG/docs.
- infra-plane test infrastructure: extend `RepositoryTestFakes`, real coverage for all
  new code paths.
- Contract handed to the consumer-side planner: MDC writes top-level numeric
  `timestampUs`; FE drives the scan via `fetchIdsByTimeRange`.

**Non-goals:**

- MDC writer changes, FE loader changes, QRE changes — owned by the second planner;
  this plan fixes only the contract they implement (see
  `sections/api-and-security.md` §7, §11).
- No changes to existing endpoints, signatures, permissions model, or `_id` string
  contract.
- No count/delete-by-filter/fetch-all primitives (research §2: no consumer needs them).
- No git publication in this plan's steps beyond the approved final stage.

## 3. Current-state constraints (evidence)

- Universal API has exactly 10 id-keyed endpoints; no filter/range/sort/limit/
  projection/index infra anywhere (`research/infra-plane-api.md` §1, §3, §6;
  `Universal_Controller.java:32-178`, `Universal_RepositoryImpl.java:74-371`).
- `_id` is contractually a String (`Universal_RepositoryImpl.java:201,268,294`) —
  BC break to change; not touched.
- Security: every endpoint must pass
  `SecurityController.hasPermittionForActionInCollection` with a
  `Permissions_Model` value; enum is {READ, WRITE, DELETE} only
  (`research/infra-plane-api.md` §2; `Universal_Service.java:37,54,72,90`).
- Trades/bookTicker docs carry time ONLY as a String inside positional arrays
  (`trade[3]`, `bookTicker[4]`) — no top-level time field
  (`research/qrenet-consumer-needs.md` §1a).
- Residency: pages mandatory; FE ceiling 10000 ids/request; trades = 10–100×
  aggTrades (`research/qrenet-consumer-needs.md` §4).
- `RepositoryTestFakes.proxyFindIterable.into()` returns the empty target list and
  `createIndex`/`sort`/`limit` are unexercised — fakes must be extended
  (`research/infra-plane-api.md` §5; `RepositoryTestFakes.java:100-101`).
- No tests exist for `Universal_Controller`/`Universal_Service` today
  (`research/infra-plane-api.md` §5).
- SDK is additive-only friendly; POST-shaped bodies; `RequestsBuilderContractTest`
  pattern established (`research/sdk-surface.md` §2-§4).

## 4. Conventions implementation must follow

- DP-3510 style: 4-space indent, `ProcessingResult<T>` everywhere, `// SECTION`
  comments, one class per concern, exceptions only at boundaries converted to
  `ProcessingResult.error(LogStatus.EXCEPTION, ...)`.
- infra-plane: `@Service`/`@Repository`/`@RestController` stereotypes; endpoint
  constants in `EndPointModule`; perf knobs via `InfraPlanePerformanceModule` +
  `builders/env/modules/InfraPlanePerformanceModuleBuilder` (all-or-nothing parse,
  `>= 1` range checks, `resolve()` cached never per-request).
- SDK: builder methods return `ProcessingResult<HttpRequest>`; adapter methods return
  `ProcessingResult<JsonNode>`; `checkBeforeProcessing` → `validateInputArgs` →
  `validateRequestBody` → `sendRequest` skeleton.
- Public repos: all changes on `main-dev` branches only (the author's main development branch); never `main`.
- Progress bars rule: N/A — no long-running batch processing added (each request is
  one bounded page query).
- Security invariants: no secrets in `String` beyond the existing `Auth-Clear-Key`
  header flow (pre-existing pattern, not worsened); no new shared mutable state
  except the `ConcurrentHashMap` index-ensure cache (thread-safe by construction).

## 5. Proposed structure

**infra-plane** (`/home/main/Projects/Repositories/own/apps/infra-plane/infra-plane/`):

- `src/main/java/io/github/dp3510/infra_plane/models/universal/TimeRangeScanRequest.java` — new
- `src/main/java/io/github/dp3510/infra_plane/models/universal/TimeRangeIdsPage.java` — new
- `src/main/java/io/github/dp3510/infra_plane/models/universal/TimeRangeDocumentsPage.java` — new
- `src/main/java/io/github/dp3510/infra_plane/models/universal/UniversalScanCursor.java` — new (package-private codec)
- `src/main/java/io/github/dp3510/infra_plane/modules/EndPointModule.java` — +2 constants
- `src/main/java/io/github/dp3510/infra_plane/modules/InfraPlanePerformanceModule.java` — +field/getter/ctor overload
- `src/main/java/io/github/dp3510/infra_plane/builders/env/modules/InfraPlanePerformanceModuleBuilder.java` — +env parse
- `src/main/java/io/github/dp3510/infra_plane/commands/status/InfraPlanePerformanceStatsCommand.java` — +`UNIVERSAL_SCAN_PAGE_SIZE` output row (config-surface completeness; F3)
- `src/main/java/io/github/dp3510/infra_plane/repositories/interfaces/Universal_RepositoryInt.java` — +2 methods
- `src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Universal_RepositoryImpl.java` — +scan core, index ensure
- `src/main/java/io/github/dp3510/infra_plane/services/Universal_Service.java` — +2 methods
- `src/main/java/io/github/dp3510/infra_plane/controllers/Universal_Controller.java` — +2 endpoints
- `src/test/java/io/github/dp3510/infra_plane/repositories/RepositoryTestFakes.java` — extend
- new tests under `src/test/java/io/github/dp3510/infra_plane/{models,modules,builders,services,controllers,repositories}/`
- docs: `docs/api/components/{universal-repository,performance-module}.md`,
  `docs/guides/configuration.md`, `docs/reference/configuration/README.md`,
  `docs/api/interfaces/endpoints.md`, `docs/testing/guarantees-registry.md`,
  `expl/README.md`, `docker/README.md`, env examples (commented)

**infra-plane-integration-sdk** (`.../sdks/infra-plane-integration-sdk/infra-plane-integration-sdk/`):

- `src/main/java/.../modules/EndPointModule.java` — +2 constants
- `src/main/java/.../request_builders/AnyDataRequestsBuilder.java` — +2 methods
- `src/main/java/.../InfraPlaneAdapter.java` — +2 methods
- `src/test/java/.../RequestsBuilderContractTest.java` — +cases
- `CHANGELOG.md`, `docs/api/components/InfraPlaneAdapter.md` (verify path), freshness footers

## 6. Ecosystem integration

- **core**: no changes; `ProcessingResult`, `ModuleManager`, `LxEnvironmentInt`
  reused as-is. Core SNAPSHOT already installed locally.
- **infra-plane**: this plan's primary target (above).
- **infra-plane-integration-sdk**: additive surface mirroring the server contract;
  consumed by feature-engine (`InfraPlaneGateway`/`UniversalDocumentsGatewayInt`),
  market-data-collector, quant-research-engine — none require changes for THIS
  initiative (consumer planner owns FE/MDC wiring).
- **Sibling services**: MDC must add `timestampUs` (contract §7 of
  api-and-security.md); FE must implement the loader scan; QRE needs nothing.
- Cross-repo effect: SDK and server must agree on path strings, JSON field names,
  and cursor opacity — fixed in `sections/api-and-security.md` §1–§4.

## 7. Data contracts

Full contract in `sections/api-and-security.md`. Summary:

- Request JSON: `{timeField, fromInclusive, toExclusive, limit?, cursor?}` —
  `timeField` = numeric top-level field (contract: `timestampUs`, long µs);
  range `[fromInclusive, toExclusive)`; `limit` ≤ 10000 (clamped), default knob 1000;
  `cursor` opaque.
- Response JSON: `{ids|documents, nextCursor, hasMore}` wrapped in
  `ProcessingResult`; cursor = Base64-url `"<lastTimeUs>:<lastId>"`, strictly-after
  resume on `(timeField, _id)`.
- Stored-document contract change (consumer side): trades/bookTicker gain top-level
  numeric `timestampUs`; no backfill (empty series DBs).
- Remote-config/remote-report: NOT relevant — no new remote configuration; the perf
  knob is env-var only, consistent with existing `INFRA_PLANE_*` knobs.

## 8. Deployment plan

Not a new deployable. infra-plane is an existing Spring Boot service; the change is a
minor-version-compatible API addition shipped in the normal image build. New optional
env var `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` documented in env examples/presets —
absent → default 1000, no deployment action required. No docker-images template work.

## 9. Control and operational surface

- New REST endpoints (above); existing `$`-commands untouched.
- New env var `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` (default 1000, `>= 1`).
- Logs: `MESSAGE`/`INFO` on success pages, `WARNING` unused here, `ERROR` validation,
  `EXCEPTION` wraps, `SECURITY` denials — per existing `LogStatus` conventions.
- Stats: `InfraPlanePerformanceStatsCommand` gains a `UNIVERSAL_SCAN_PAGE_SIZE` row
  (ip-01); index ensures remain invisible to app stats (visible via Mongo
  `listIndexes` only).

## 10. Step decomposition

Consumer-side steps (MDC `timestampUs`, FE loader scan) are OUT of this plan's step
table — the second planner owns them; the contract they must satisfy is
`sections/api-and-security.md` §7 + §11. Steps below are ordered; `ip-*` =
infra-plane repo, `sdk-*` = SDK repo, `verify` = cross-repo.

### Step ip-01 — Add UNIVERSAL_SCAN_PAGE_SIZE perf knob
- id: ip-01
- stage: implementation
- title: Env-tunable scan page-size knob in InfraPlanePerformanceModule + builder
- goal: `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` (default 1000, >=1, all-or-nothing) exposed via `getUniversalScanPageSize()` without breaking the existing 3-arg constructor.
- depends_on: []
- touches: [infra-plane `modules/InfraPlanePerformanceModule.java`, `builders/env/modules/InfraPlanePerformanceModuleBuilder.java`, `commands/status/InfraPlanePerformanceStatsCommand.java`]
- inputs: [sections/api-and-security.md §10, research/infra-plane-api.md §3, InfraPlanePerformanceModule.java:34-91, InfraPlanePerformanceModuleBuilder.java:37-66, InfraPlanePerformanceStatsCommand.java:29-35]
- outputs: [new field/getter, full ctor matrix per §10 (no-arg, 3-arg, existing (long,int,int,LxSecurityPolicyInt), NEW (long,int,int,int), NEW (long,int,int,int,LxSecurityPolicyInt)), builder parse + range check, stats-command row]
- acceptance:
  - ALL existing ctor signatures preserved and delegate correctly; new `(long,int,int,int)` and `(long,int,int,int,LxSecurityPolicyInt)` added; `ARE_SET` semantics preserved
  - builder honors env var, rejects `<= 0` failing whole build
  - `InfraPlanePerformanceStatsCommand` prints `UNIVERSAL_SCAN_PAGE_SIZE` row
  - `mvn -B -ntp -f infra-plane/pom.xml -DskipTests compile` green (run from repo parent dir containing `infra-plane/`)
- size: one module + its builder + one stats row

### Step ip-02 — Scan request/page models + cursor codec
- id: ip-02
- stage: implementation
- title: TimeRangeScanRequest, TimeRangeIdsPage, TimeRangeDocumentsPage, UniversalScanCursor
- goal: Typed request/page models and a tested Base64-url cursor codec (`<lastTimeUs>:<lastId>`, strictly-after semantics helpers).
- depends_on: []
- touches: [infra-plane `models/universal/` (new package)]
- inputs: [sections/api-and-security.md §2-§4]
- outputs: [4 new classes under `io.github.dp3510.infra_plane.models.universal`]
- acceptance:
  - JSON field names exactly `timeField`, `fromInclusive`, `toExclusive`, `limit`, `cursor`; page fields `ids`/`documents`, `nextCursor`, `hasMore`
  - cursor round-trips time+id incl. `_id` containing `:`; malformed input rejected cleanly
  - `mvn -B -ntp -f infra-plane/pom.xml -DskipTests compile` green
- size: one package, four small classes

### Step ip-03 — Repository time-range scan implementation
- id: ip-03
- stage: implementation
- title: fetchIdsByTimeRange/fetchDocsByTimeRange in Universal_RepositoryInt + Impl
- goal: Single indexed range query with `(timeField,_id)` sort, `limit = pageSize+1` probe, cursor resume predicate, lazy compound-index ensure via `ConcurrentHashMap`, projection `_id`-only for ids variant.
- depends_on: [ip-01, ip-02]
- touches: [`repositories/interfaces/Universal_RepositoryInt.java`, `repositories/implementations/Universal_RepositoryImpl.java`]
- inputs: [sections/api-and-security.md §3-§6, Universal_RepositoryImpl.java:29-405]
- outputs: [interface +2 methods, impl scan core + ensured-index cache + validation]
- acceptance:
  - filter = `gte(timeField,from) AND lt(timeField,to) AND (cursor resume)`; sort compound `(timeField ASC, _id ASC)`; limit pageSize+1
  - ids variant projects `_id` only and returns `List<String>`; docs variant returns `List<Document>`
  - `createIndex(compoundIndex(ascending(timeField), ascending("_id")))` issued once per (db,col,timeField) SUCCESS — failures are NEVER cached (next call retries); concurrency semantics pinned (atomic ensure or benign duplicate idempotent createIndex — implementer chooses, ip-07 tests it); EXCEPTION on createIndex failure, never unindexed scan
  - pageSize = min(limit-or-knob, 10000); `hasMore`/`nextCursor` per contract
  - `timeField` validation rejects `_id`, `..`, leading/trailing `.`; `fromInclusive`/`toExclusive` are boxed `Long` — absent → ERROR (no silent epoch-0)
  - `mvn -B -ntp -f infra-plane/pom.xml -DskipTests compile` green
- size: one repository pair, one concern

### Step ip-04 — Service methods with READ permission gate
- id: ip-04
- stage: implementation
- title: Universal_Service.fetchIdsByTimeRange/fetchDocsByTimeRange
- goal: Two service methods mirroring `fetchManyById` (`Universal_Service.java:82-98`): `hasPermittionForActionInCollection(..., Permissions_Model.READ)` → repo call; denial → SECURITY "Access denied."; try/catch → EXCEPTION.
- depends_on: [ip-03]
- touches: [`services/Universal_Service.java`]
- inputs: [sections/api-and-security.md §8, Universal_Service.java:82-98]
- outputs: [+2 methods]
- acceptance:
  - both methods gate on `Permissions_Model.READ` (no new enum value)
  - `mvn -B -ntp -f infra-plane/pom.xml -DskipTests compile` green
- size: one class, two methods

### Step ip-05 — Controller endpoints + EndPointModule constants
- id: ip-05
- stage: implementation
- title: POST /fetch-ids-by-time-range + /fetch-docs-by-time-range
- goal: Two `@PostMapping` endpoints with the standard header/param/body pattern; `AuthHashSupport.hashAuthClearKey` pre-hash; constants `UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT`, `UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT`.
- depends_on: [ip-04]
- touches: [`controllers/Universal_Controller.java`, `modules/EndPointModule.java`]
- inputs: [sections/api-and-security.md §1, Universal_Controller.java:62-89]
- outputs: [+2 constants, +2 endpoint methods]
- acceptance:
  - paths exactly `/fetch-ids-by-time-range`, `/fetch-docs-by-time-range` under `/infra-plane/universal`
  - auth-hash failure returns error result before service call; body binds to `TimeRangeScanRequest`
  - `mvn -B -ntp -f infra-plane/pom.xml -DskipTests compile` green
- size: one controller, two endpoints

### Step ip-06 — Extend RepositoryTestFakes for scan testing
- id: ip-06
- stage: tests
- title: Fake FindIterable list results, createIndex recording, fluent sort/limit capture
- goal: `proxyFindIterable`/`RecordingCollectionFactory` can return canned `List<Document>` from `into()`, record `createIndex` specs, and capture `sort`/`limit`/`projection` args so repo tests can assert the query shape.
- depends_on: []
- touches: [`src/test/.../repositories/RepositoryTestFakes.java`]
- inputs: [research/infra-plane-api.md §5, RepositoryTestFakes.java:39-206]
- outputs: [extended fakes; existing tests must still pass]
- acceptance:
  - `into(target)` populates target with scripted docs; `createIndex` recorded; fluent calls self-return
  - existing fake consumers (`PerformanceConfigResetTest`, lazy-resolution tests) still green
  - `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='*RepositoryTestFakes*,PerformanceConfigResetTest'` green (adjust filter to actual test names)
- size: one test-support class

### Step ip-07 — Repository scan tests
- id: ip-07
- stage: tests
- title: Coverage for fetchIdsByTimeRange/fetchDocsByTimeRange repo paths
- goal: Tests for: range filter bounds, cursor resume predicate, pageSize+1 probe → hasMore/nextCursor, ids projection, index-ensure once-per-key, validation errors (null request, bad timeField incl. `_id`/`..`/edge-dot cases, null `fromInclusive`/`toExclusive` boxed-Long absence vs explicit 0, bad cursor, limit<1, clamp>10000), empty page INFO, exception → EXCEPTION. PLUS the mandatory concurrency test (shared-mutable-state invariant): N threads racing first scan on the same `(db,collection,timeField)` produce correct results with pinned ensure semantics (at most benign duplicate idempotent `createIndex`, or exactly-once), AND a `createIndex` failure is never cached (next call retries).
- depends_on: [ip-03, ip-06]
- touches: [`src/test/.../repositories/` new test class(es)]
- inputs: [sections/api-and-security.md §3-§6, §9, ip-06 fakes]
- outputs: [new JUnit 5 test class(es) mirroring package layout]
- acceptance:
  - every branch of the scan core has a test (pipeline rule: ALL implemented behavior tested), including the `ensuredScanIndexes` concurrency test and failure-not-cached retry
  - `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='<NewTestClass>'` green
- size: one test class group for one repo pair

### Step ip-08 — Service/controller/perf-module tests
- id: ip-08
- stage: tests
- title: Coverage for service gate, controller auth path, knob builder
- goal: Service tests: READ-permission gate invoked (denial → SECURITY result; use unregistered-service denial path per `SecurityControllerTest` patterns), validation passthrough. Controller tests: auth-hash failure short-circuit, endpoint wiring (direct instantiation, no Spring context — verify feasibility; if `Universal_Service` can't be faked, test through real service+repo+fakes chain). Builder/module/stats tests: env parse, default, `<=0` rejection, full ctor matrix incl. policy-injection overload, `InfraPlanePerformanceStatsCommand` row output.
- depends_on: [ip-01, ip-04, ip-05]
- touches: [`src/test/.../{services,controllers,modules,builders}/` new/extended test classes]
- inputs: [sections/api-and-security.md §8-§10, SecurityControllerTest patterns, research/infra-plane-api.md §5]
- outputs: [new/extended JUnit 5 tests]
- acceptance:
  - denial path returns `LogStatus.SECURITY`; success path reaches repo via fakes
  - `mvn -B -ntp -f infra-plane/pom.xml test` green for touched classes
- size: one test class group across small classes

### Step ip-09 — infra-plane docs sync
- id: ip-09
- stage: docs
- title: Document endpoints, knob, index behavior, guarantees registry
- goal: Update `docs/api/interfaces/endpoints.md` (+2 endpoints), `docs/api/components/universal-repository.md` (scan ops, index ensure, knob), `docs/api/components/performance-module.md` (new knob row), `docs/guides/configuration.md` + `docs/reference/configuration/README.md` (env var), `docs/testing/guarantees-registry.md` (mark scan wiring tested), `expl/README.md` + `docker/README.md` + env examples (commented knob), accurate `Last verified` footers.
- depends_on: [ip-05, ip-07, ip-08]
- touches: [infra-plane `docs/`, `expl/`, `docker/` doc surfaces]
- inputs: [landed code state — docs describe what IS, sections/api-and-security.md]
- outputs: [updated markdown]
- acceptance:
  - `bash tools/docs/check-docs.sh` green (verify script exists at infra-plane repo root; if absent, run repo's documented docs gate)
  - every claim matches landed code (field names, defaults, paths)
- size: docs-only pass

### Step sdk-01 — SDK endpoint constants, builder methods, adapter methods
- id: sdk-01
- stage: implementation
- title: fetchIdsByTimeRange/fetchDocsByTimeRange across EndPointModule → AnyDataRequestsBuilder → InfraPlaneAdapter
- goal: Additive SDK surface per `sections/sdk-surface.md` §1: 2 constants, 2 builder methods (POST, `request.toString()` body), 2 adapter methods (`checkBeforeProcessing`→`validateInputArgs`→`validateRequestBody`→`sendRequest`, return `ProcessingResult<JsonNode>`).
- depends_on: []
- touches: [SDK `modules/EndPointModule.java`, `request_builders/AnyDataRequestsBuilder.java`, `InfraPlaneAdapter.java`]
- inputs: [sections/sdk-surface.md §1-§2, sections/api-and-security.md §1-§2]
- outputs: [+2 constants, +2 builder methods, +2 adapter methods]
- acceptance:
  - path strings identical to server constants; POST; URI query params URL-encoded
  - `mvn -B -ntp -f infra-plane-integration-sdk/pom.xml -DskipTests compile` green (from SDK repo dir)
- size: three files, one feature

### Step sdk-02 — SDK contract tests
- id: sdk-02
- stage: tests
- title: RequestsBuilderContractTest coverage for both new builder methods
- goal: Assert method POST, URI path+encoded params, serialized body, headers, error-not-throw with `SECURITY` propagation — mirroring existing cases.
- depends_on: [sdk-01]
- touches: [SDK `src/test/.../RequestsBuilderContractTest.java`]
- inputs: [sections/sdk-surface.md §3, existing test file]
- outputs: [+test cases]
- acceptance:
  - `mvn -B -ntp -f infra-plane-integration-sdk/pom.xml test -Dtest=RequestsBuilderContractTest` green
- size: one test class

### Step sdk-03 — SDK changelog + API docs
- id: sdk-03
- stage: docs
- title: CHANGELOG Unreleased entries + adapter doc page + freshness footers
- goal: Record additions and request/response contract in CHANGELOG and `docs/api` adapter page; keep test-count convention if applicable.
- depends_on: [sdk-02]
- touches: [SDK `CHANGELOG.md`, `docs/api/**`]
- inputs: [sections/sdk-surface.md §4, landed SDK code]
- outputs: [updated markdown]
- acceptance:
  - `bash tools/docs/check-docs.sh` green; `git diff --check` clean
- size: docs-only pass

### Step verify — Cross-repo verification
- id: verify
- stage: expl
- title: Full clean verify in both repos + docs gates
- goal: Prove the whole initiative builds and tests green end-to-end.
- depends_on: [ip-09, sdk-03]
- touches: []
- inputs: [all prior outputs]
- outputs: [verification evidence for STATUS.md]
- acceptance:
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` green (from infra-plane repo dir)
  - `mvn -B -ntp -f infra-plane-integration-sdk/pom.xml clean verify` green (from SDK repo dir)
  - `bash tools/docs/check-docs.sh` green in both repos (where the script exists)
- size: verification only

## 11. Verification plan

Discovered commands (never assume generics):

```bash
# infra-plane (module dir is infra-plane/; no root pom)
cd /home/main/Projects/Repositories/own/apps/infra-plane
mvn -B -ntp -f infra-plane/pom.xml clean verify
# docs gate — verify script presence; sibling repos use tools/docs/check-docs.sh

# SDK
cd /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk
mvn -B -ntp -f infra-plane-integration-sdk/pom.xml clean verify
bash tools/docs/check-docs.sh
git diff --check
```

Prereqs: core `2.0.0-beta-01-SNAPSHOT` installed locally (confirmed per orchestrator);
SDK also needs infra-plane SNAPSHOT? — SDK depends only on core + jackson per
research §header; verify at build time. jcstress profile exists
(`-Pjcstress`) — NOT required: no locks/atomicity primitives are added; the only new
shared mutable state is the `ConcurrentHashMap` index-ensure cache, whose
concurrency correctness is pinned by the dedicated ip-07 concurrency test (racing
first-access + failure-not-cached), satisfying the shared-mutable-state invariant
without jcstress scenarios.

## 12. Publication plan

- Both repos PUBLIC, dev-first: all commits on `main-dev` branches, never `main`.
- Commit split (logically separated, ordered):
  1. infra-plane: perf knob (ip-01) → models+cursor (ip-02) → repo scan (ip-03) →
     service (ip-04) → controller (ip-05) — could group 01+02 as "scan contract",
     03-05 as "scan endpoints"; tests as separate commit(s); docs as final commit.
  2. SDK: surface commit (sdk-01) → tests (sdk-02) → docs/changelog (sdk-03).
- Push + PR only on explicit user request after green local verify; merge to `main`
  only after green CI on `main-dev`.

## 13. Open questions — RESOLVED by user (2026-12-21)

1. **Both endpoints vs ids-only?** BOTH — `fetch-ids-by-time-range` and
   `fetch-docs-by-time-range`.
2. **Auto-index vs ops-provisioned?** Lazy auto-index in infra-plane.
3. **`timeField` generic vs fixed `timestampUs`?** Generic validated `timeField`
   parameter (consumer contract fixes `timestampUs`).
4. **Field name** — user rejected `timestampUs` then reinstated it ("use before
   rejected name"): **`timestampUs` CONFIRMED** as the contract field.
5. **Clamping vs erroring on `limit > 10000`?** Clamp per plan.
6. **Controller test feasibility** — accepted as planned (real service+repo+fakes
   chain where no mocking path exists; e2e stays manual/evidence-gated).
