# Critic verdict — universal-api-expansion (API/security/contract lens)

- Lens: API/security/contract correctness (endpoint layering vs real code, auth gate, injection safety, cursor/pagination, BSON typing, SDK BC, consumer↔provider contract consistency).
- Reviewed: PLAN.md + sections/{api-and-security,sdk-surface,consumer-contract,consumer-steps}.md + research/*.md, dated 2026-12-21 (STATUS: INTAKE/DRAFT).
- Evidence verified against: `infra-plane/.../controllers/Universal_Controller.java`, `services/Universal_Service.java`, `repositories/implementations/Universal_RepositoryImpl.java`, `repositories/interfaces/Universal_RepositoryInt.java`, `security/SecurityController.java`, `models/service/Permissions_Model.java`, `modules/{EndPointModule,InfraPlanePerformanceModule}.java`, `builders/env/modules/InfraPlanePerformanceModuleBuilder.java`, `commands/status/InfraPlanePerformanceStatsCommand.java`, `src/test/.../repositories/RepositoryTestFakes.java`, and SDK `AnyDataRequestsBuilder.java`/`InfraPlaneAdapter.java`/`EndPointModule.java`/`RequestsBuilderContractTest.java`.

## Verdict: CHANGES

The core design is sound and well-evidenced — layering matches reality, the READ gate is correct, the cursor math is right, and the consumer/provider contracts are consistent. However there is one mandatory-test gap (shared mutable state without a concurrency test, violating the pipeline/user invariant), one underspecified BC surface (performance-module constructor matrix vs the existing policy-injection overload), and one missed integration point (performance stats command). Corrections are precise and small; no redesign needed.

## Findings (ordered by severity)

### F1 — REQUIRED: no concurrency test for the new shared mutable state `ensuredScanIndexes`

- Location: PLAN.md §9/§11 (lines ~159-160, 374-378), step ip-03 acceptance, step ip-07 test list; sections/api-and-security.md §6.
- Evidence: the plan introduces `ConcurrentHashMap<String, Boolean> ensuredScanIndexes` on the singleton `@Repository` bean (`Universal_RepositoryImpl`) — new shared mutable state reachable from concurrent HTTP request threads. PLAN.md §11 explicitly waives jcstress ("covered by design not jcstress") and no step requires a concurrency test. The user rules and pipeline invariants state: "changes to locks, atomicity, or shared mutable state must ship concurrency tests."
- Required correction: extend ip-07 (or ip-03 acceptance) to require a concurrency test proving: (a) N threads racing the first scan for the same `(db, collection, timeField)` produce correct results with at most idempotent duplicate `createIndex` calls (or exactly-once via `computeIfAbsent`-style atomicity — implementation choice, but the test must pin the chosen semantics); (b) a `createIndex` failure is NOT cached — the next call retries (see F4).

### F2 — REQUIRED: `InfraPlanePerformanceModule` constructor matrix is underspecified and risks a BC break

- Location: PLAN.md step ip-01 (lines ~173-182), sections/api-and-security.md §10 ("BC note").
- Evidence: the module already has THREE public constructors — no-arg, `(long,int,int)` delegating to `(long,int,int,LxSecurityPolicyInt)` (`InfraPlanePerformanceModule.java:50-91`). The existing 4-arg ctor is the **policy-injection** overload `(long,int,int,LxSecurityPolicyInt)`, used by `InfraPlanePerformanceModuleSecurityTest.java:96,122,139,163,171`. The plan says "new 4-arg ctor (3-arg delegates with default 1000)" but never mentions the policy overload. A naive `(long,int,int,int)` addition collides conceptually with "4-arg" wording and, worse, the policy-injection path needs a `(long,int,int,int,LxSecurityPolicyInt)` overload or it silently loses the ability to set the new knob under a strict policy.
- Required correction: ip-01 must spell out the full constructor matrix: no-arg → all defaults incl. `UNIVERSAL_SCAN_PAGE_SIZE=1000`; 3-arg → delegates with scan default; existing `(long,int,int,LxSecurityPolicyInt)` → delegates with scan default; new `(long,int,int,int)` and `(long,int,int,int,LxSecurityPolicyInt)` full ctors. Also state that the `performanceConfig()` fallback `new InfraPlanePerformanceModule()` (`Universal_RepositoryImpl.java:403`) yields the default — and that `ARE_SET` semantics are preserved (builder-produced instances only).

### F3 — REQUIRED: missed integration point — `InfraPlanePerformanceStatsCommand` enumerates every knob

- Location: PLAN.md step table (ip-01/ip-09 touches), sections/api-and-security.md §10 docs list.
- Evidence: `commands/status/InfraPlanePerformanceStatsCommand.java:31-33` prints `SAVED_ENTITIES_IDLE_TTL_MS`, `SAVED_ENTITIES_MAX_SIZE`, `UNIVERSAL_BATCH_SIZE` rows. The plan adds a fourth env knob but never mentions updating this command — config-surface drift the end-of-task config-consistency audit would flag.
- Required correction: add `outputRows.put("UNIVERSAL_SCAN_PAGE_SIZE", module.getUniversalScanPageSize())` to ip-01 or ip-09 touches, and update `InfraPlanePerformanceStatsCommandTest` expectations accordingly.

### F4 — SHOULD-FIX: index-ensure failure/cost semantics under-specified

- Location: sections/api-and-security.md §6; PLAN.md ip-03 acceptance.
- Evidence/reasoning:
  - Plan says "on miss, call `createIndex` once and record success" — it must explicitly state **failures are never cached** (a transient Mongo error must not permanently disable scans for that key until restart). Currently implied, not pinned; F1's test (b) covers it but the design text should say it.
  - The cache is unbounded and keyed by caller-controlled `(dataBaseName, collectionName, timeField)`; any READ-authorized service can mint arbitrary keys and trigger `createIndex` on arbitrary field paths. Mongo caps ~64 indexes per collection → `createIndex` error → `EXCEPTION` for every subsequent scan on that collection. The plan should document this limitation and the synchronous first-hit index-build cost on non-empty collections (open question §13.2 gestures at it but §6 doesn't record the operational caveat).
- Required correction: one paragraph in api-and-security.md §6 recording: failures not cached; index-count exhaustion surfaces as `EXCEPTION`; first-hit build is synchronous and bounded by collection size (acceptable for the empty series DBs, documented for other collections).

### F5 — SHOULD-FIX: request-deserialization failures escape the `ProcessingResult` envelope

- Location: sections/api-and-security.md §3/§9; consumer-contract.md §2 ("Errors are HTTP 200 with success=false").
- Evidence: `@RequestBody TimeRangeScanRequest` is deserialized by Spring before the controller runs. Malformed JSON or wrong JSON types (e.g., `"fromInclusive": "abc"`, `fromInclusive` as a JSON string with non-numeric content) throw `HttpMessageNotReadableException` → HTTP 4xx/5xx, NOT the HTTP-200 `ProcessingResult` payload the contract advertises. Jackson will coerce `"123"`→`long` silently (acceptable), but the boundary behavior is undocumented.
- Required correction: document in api-and-security.md §9 that transport/deserialization failures are the only errors outside the `ProcessingResult` envelope, and that consumers must tolerate HTTP-level errors in addition to `success=false` payloads. (Optional hardening: `@JsonFormat`/primitive-vs-`Long` choice — implementer's call, but the caveat must be written down.)

### F6 — MINOR: `timeField` validation edge cases and "required" semantics need pinning

- Location: api-and-security.md §2 table + §5 step 2; ip-02/ip-03 acceptance.
- Evidence: regex `^[A-Za-z_][A-Za-z0-9_.]*$` correctly excludes `$` and all operator characters — **no BSON field-path/operator injection is possible** (verified: `Filters.gte(fieldName, value)` treats the string purely as a path; `$where`/`$expr` cannot be smuggled). Two gaps: (a) `..`, trailing `.`, and `_id` all pass the regex — `_id` is a string so numeric range simply matches nothing (harmless), but `a..b` reaches Mongo and fails → `EXCEPTION` not `ERROR`; make this an explicit tested case or tighten the regex; (b) `fromInclusive`/`toExclusive` are declared "required" yet as primitive `long` an absent field silently becomes `0` — either document that epoch-0 bounds are legal or reject via `Long`/`@NotNull`-style validation.
- Required correction: add these as explicit ip-03/ip-07 test cases and one sentence in §2.

### F7 — MINOR (doc accuracy): service codes against the concrete impl, not the interface

- Location: api-and-security.md §5 ("interface is the contract other modules code against").
- Evidence: `Universal_Service` injects `Universal_RepositoryImpl` (concrete), not `Universal_RepositoryInt` (`Universal_Service.java:19,23`). Adding the two methods to the interface is still correct for consistency, but the claim is inaccurate.
- Required correction: fix the sentence; no code impact.

## Verified-sound items (no change needed)

- **Auth gate**: `hasPermittionForActionInCollection(..., Permissions_Model.READ)` is exactly the existing fetch gate (`Universal_Service.java:72,90`; `SecurityController.java:116-125` → `isServiceAuthorized` + `ValidateAction.serviceToCollection`). Enum is {READ,WRITE,DELETE} (`Permissions_Model.java:7-11`); READ reuse is correct, no privilege expansion beyond what READ already implies (plan §8 documents the enumeration consequence honestly).
- **Endpoint layering**: controller header-hash → service permission → repo pattern matches `Universal_Controller.java:62-89` verbatim; constants go in `EndPointModule` UNIVERSAL block (`EndPointModule.java:64-81`); root `/infra-plane/universal` confirmed.
- **Cursor math**: sort `(timeField ASC, _id ASC)` + resume `(timeField > last) OR (timeField == last AND _id > lastId)` is the correct strictly-after predicate for duplicate timestamps; `_id` is contractually String (`getString("_id")` enforced at `Universal_RepositoryImpl.java:201,268,294`), so string comparison is type-safe; `+1` probe for `hasMore` is correct; `nextCursor` null iff `!hasMore` is consistent across api-and-security §3-4, consumer-contract §2, consumer-steps.
- **Cursor codec**: Base64-url of `"<long>:<id>"` split on FIRST `:` is safe (`:` can't appear in a long; `_id` may contain `:`); plan even contemplates the `|` variant. Round-trip incl. `:`-containing `_id` is an ip-02 acceptance criterion.
- **BSON typing**: `timestampUs` as BSON long vs query `long` matches (Mongo numeric comparison spans int/long/double; string values correctly never match — consistent with "string timestamps NOT supported"). Consumer JSON integer ~1.7e15 fits `long`. Sound.
- **SDK surface**: verified against real code — `buildJsonPostRequest(uri, request.toString())`, `encodeQueryParam`, `checkBeforeProcessing → validateInputArgs → validateRequestBody → sendRequest` skeleton, `ProcessingResult<JsonNode>` return all match `AnyDataRequestsBuilder.java:99-120` and `InfraPlaneAdapter.java:265-288`. Purely additive = BC-safe; `-Xlint:all -Werror` noted; dev-first rule noted.
- **Contract consistency**: field names (`timeField/fromInclusive/toExclusive/limit/cursor` → `ids|documents/nextCursor/hasMore`), clamp-at-10000, `hasMore==false` termination, opaque-cursor-passthrough, error-via-`ProcessingResult` are identical across provider and consumer sections. No contradictions found.
- **Fakes gap claim**: `RepositoryTestFakes.proxyFindIterable.into()` returns the target arg unchanged (line 100-101) and `createIndex`/`sort`/`limit`/`projection` are unexercised — plan's ip-06 extension is accurate and necessary.
- **Design-note accuracy**: the "deliberately not a workload" reasoning (`Universal_RepositoryImpl.java:31-48`) genuinely does not cover a bounded single range query; plan correctly adds a clarifying comment rather than overclaiming.

## Open questions / unverified assumptions

- Whether Spring/Jackson version on infra-plane coerces quoted numerics — assumed standard; F5 makes the boundary explicit regardless.
- Mongo per-collection index cap (64) assumed; if the deployment raises it, F4's caveat still stands.
- `docs/api/interfaces/endpoints.md` and `docs/api/components/performance-module.md` existence was assumed from the docs-gate convention; ip-09 already says "verify path".
