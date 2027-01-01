# Critic verdict r2 — universal-api-expansion (API/security/contract lens, re-review)

- Lens: API/security/contract correctness — re-review of the planner's revision against every finding in `reviews/critic-api-design.md` (F1-F7) plus the cosmetic advisories in `reviews/critic-completeness-steps.md`, plus a fresh contradiction pass.
- Reviewed: PLAN.md + sections/{api-and-security,consumer-contract,consumer-steps,sdk-surface}.md + STATUS.md revision log, post-revision state (STATUS still DRAFT).
- Re-verified against real code: `modules/InfraPlanePerformanceModule.java:50-91`, `builders/env/modules/InfraPlanePerformanceModuleBuilder.java:37-66`, `commands/status/InfraPlanePerformanceStatsCommand.java:19-35`, `repositories/implementations/Universal_RepositoryImpl.java:384-403`, `src/test/.../commands/status/InfraPlanePerformanceStatsCommandTest.java`, `src/test/.../modules/InfraPlanePerformanceModuleSecurityTest.java`.

## Verdict: APPROVED

Every blocking finding from round 1 is resolved in the plan text itself (not merely claimed in STATUS.md), each correction was re-verified against the actual source, and the revision introduced no new contradictions. Two residual nits are advisory-only and do not block user approval.

## Finding-by-finding verification

### F1 — RESOLVED (concurrency test for `ensuredScanIndexes`)

- `PLAN.md:267` (ip-07 goal) now explicitly requires "the mandatory concurrency test (shared-mutable-state invariant): N threads racing first scan on the same `(db,collection,timeField)` produce correct results with pinned ensure semantics (at most benign duplicate idempotent `createIndex`, or exactly-once), AND a `createIndex` failure is never cached (next call retries)."
- `PLAN.md:273` (ip-07 acceptance) makes it a gate: "every branch of the scan core has a test … including the `ensuredScanIndexes` concurrency test and failure-not-cached retry."
- `sections/api-and-security.md:177-182` (§6) pins the implementation choice: `computeIfAbsent`-style atomic ensure OR benign duplicate `createIndex`, either way proven by the ip-07 test.
- `PLAN.md:379-384` (§11) jcstress waiver reworded to cite the ip-07 test as the concurrency proof for the new shared mutable state — satisfies the "shared mutable state must ship concurrency tests" invariant.

### F2 — RESOLVED (full ctor matrix, no BC break)

- Real code confirmed: exactly three public ctors — `()` (l.50-62), `(long,int,int)` delegating to `(long,int,int,null)` (l.64-70), `(long,int,int,LxSecurityPolicyInt)` (l.76-91).
- `api-and-security.md:258-274` (§10) now spells the complete five-ctor matrix: no-arg (defaults incl. `UNIVERSAL_SCAN_PAGE_SIZE=1000`), 3-arg (delegates, scan default), existing `(long,int,int,LxSecurityPolicyInt)` preserved with scan default, NEW `(long,int,int,int)`, NEW `(long,int,int,int,LxSecurityPolicyInt)` as the single full ctor.
- Signature-collision check: `(long,int,int,int)` vs `(long,int,int,LxSecurityPolicyInt)` differ in the 4th parameter type — no erasure/signature collision; the 5-arg form is unambiguous. `ARE_SET` semantics preserved (builder-produced instances only).
- `performanceConfig()` fallback verified at `Universal_RepositoryImpl.java:403` → `new InfraPlanePerformanceModule()` yields defaults, no change needed — as the plan states.
- `ip-01` acceptance (`PLAN.md:180`) requires all existing signatures preserved + both new ctors + `ARE_SET`; `ip-08` (`PLAN.md:281`) requires ctor-matrix tests "incl. policy-injection overload" — matching `InfraPlanePerformanceModuleSecurityTest`'s use of the policy ctor.

### F3 — RESOLVED (stats-command knob row)

- Real file verified: `InfraPlanePerformanceStatsCommand.java:29-33` enumerates `ARE_SET`, `SAVED_ENTITIES_IDLE_TTL_MS`, `SAVED_ENTITIES_MAX_SIZE`, `UNIVERSAL_BATCH_SIZE` — exactly the knob list the plan now extends.
- Plan coverage is complete: `PLAN.md:96` (structure), `ip-01` touches (`PLAN.md:176`), `ip-01` acceptance (`PLAN.md:182` "prints `UNIVERSAL_SCAN_PAGE_SIZE` row"), `PLAN.md:159-161` (§9 stats), `api-and-security.md:281-284` (§10, with "update its test expectations"), `ip-08` goal (`PLAN.md:281`). `InfraPlanePerformanceStatsCommandTest.java` exists and is the right place for the expectation update.

### F4 — RESOLVED (index-ensure failure/cost semantics)

- `api-and-security.md:162-176` (§6) now records all four required points: failures NEVER cached (next call retries), unbounded caller-keyed cache with arbitrary `createIndex` on caller-chosen field paths, ~64-index Mongo cap → `EXCEPTION` on every subsequent scan, synchronous first-hit build bounded by collection size (trivial on the empty series DBs).

### F5 — RESOLVED (transport-error boundary caveat)

- `api-and-security.md:243-250` (§9) documents that `@RequestBody` deserialization failures (`HttpMessageNotReadableException` → HTTP 4xx/5xx) are the ONLY error class outside the `ProcessingResult` envelope, and that consumers MUST tolerate HTTP-level failures; quoted-numeric Jackson coercion noted.
- `sdk-surface.md:111-114` (§4) propagates the same caveat into the SDK docs step.

### F6 — RESOLVED (`timeField` edges + boxed-`Long` bounds)

- `api-and-security.md:52-54` (§2): `fromInclusive`/`toExclusive` declared boxed `Long`, absent → `null` → `LogStatus.ERROR` (no silent epoch-0); `timeField` regex PLUS explicit rejection of `_id`, `..`, leading/trailing `.`.
- `api-and-security.md:234-238` (§9) error table carries the matching rows; `ip-03` acceptance (`PLAN.md:215`) and `ip-07` goal (`PLAN.md:267`) pin the test cases including "null `fromInclusive`/`toExclusive` boxed-Long absence vs explicit 0" and bad-`timeField` variants.

### F7 — RESOLVED (service-codes-against-concrete claim)

- `api-and-security.md:107-110` (§5) now states correctly: "the service injects the CONCRETE `Universal_RepositoryImpl` (`Universal_Service.java:19,23`) — the interface addition keeps the contract uniform but is not what the service codes against."

### Advisories — all RESOLVED

- Cursor encoding: `api-and-security.md:77-85` (§3) states only the decided encoding `Base64.getUrlEncoder()` of `"<lastTimeUs>:<lastId>"`, split on FIRST `:`; the `|` musing is gone. `consumer-contract.md:88-89` repeats the same decided form consistently.
- Step count: `STATUS.md:42` now reads "13 provider steps (ip-01..ip-09, sdk-01..sdk-03, verify); 22 total incl. 9 consumer steps" — correct (9+3+1=13; 13+9=22).
- `consumer-steps.md:122` (uapi-fe-01 touches) now lists exactly the six `AbstractSeriesDataLoader` subclasses and explicitly notes `KlinesDataLoader`/`AggTradesDataLoader` do NOT extend it and are untouched.

## New-contradiction pass (revision-introduced)

- `PLAN.md:82-83` says the `ConcurrentHashMap` cache is "thread-safe by construction" while `api-and-security.md:177` correctly notes CHM alone doesn't make check-then-act atomic. Not a contradiction — §4 refers to map safety, §6+ip-07 pin ensure semantics — but the wording is slightly loose. Trivial; no change required.
- `api-and-security.md:234` lists `from > to` under ERROR while §2 says equality is a legal empty page — consistent (strictly-greater errors, equality allowed); no conflict.
- `ip-01` does not explicitly name the new 4-arg ctor as the builder's delegation target, but "wired exactly like `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`" + acceptance "builder honors env var" make it unambiguous. Acceptable.
- All cross-doc field names (`timeField`/`fromInclusive`/`toExclusive`/`limit`/`cursor` → `ids|documents`/`nextCursor`/`hasMore`), clamp-at-10000, `hasMore==false` termination, and opaque-cursor passthrough remain identical across api-and-security §2-§4, consumer-contract §2, consumer-steps uapi-fe-01, and sdk-surface §1.

## Advisory findings (non-blocking)

1. **`consumer-contract.md:92`** still states "Errors are HTTP 200 with `success=false` `ProcessingResult` payload" without the transport-level caveat. The authoritative caveat exists in `api-and-security.md:243-250` and `sdk-surface.md:111-114`, and F5's required correction targeted §9 — satisfied. Recommend (not require) one sentence in consumer-contract §2 so the doc FE implementers actually read carries the HTTP-4xx/5xx exception.
2. **`ip-08` touches** (`PLAN.md:283`) lists `src/test/.../{services,controllers,modules,builders}/` but the stats-command test lives under `src/test/.../commands/status/`. The step goal explicitly covers "`InfraPlanePerformanceStatsCommand` row output," so coverage is intended; the touches glob just doesn't literally include the directory. Cosmetic.

## Open questions / unverified assumptions

- Whether the builder's new-ctor call site compiles as expected is deferred to ip-01's compile acceptance — standard.
- No remaining unverified plan claims found in this lens.
