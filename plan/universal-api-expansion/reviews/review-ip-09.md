# Review — ip-09 (infra-plane docs sync)

- Step: ip-09 — infra-plane docs sync (stage: docs)
- Review round: 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

Reviewer-run verification (all independent of the implementer report):

- `bash tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint 0 issues /
  149 files, links OK, mermaid OK 16 blocks, freshness OK 50 scanned /
  29 exemptions).
- `git status --short` + `stat` mtimes: every Java/test file's mtime ≤ 19:15
  (ip-01..ip-08 work); every docs/expl/docker file ≥ 19:19 (ip-09 window).
  ip-09 touched NO production or test sources; pre-existing dirty state
  (`AGENTS.md`, all ip-* code) untouched; branch `main-dev`, no commits.
- `grep -c "@\(Get|Post|Put|Delete|Patch\)Mapping" controllers/*.java` → **39**,
  matching the new "39 mapped endpoints across 6 controllers" claim.

Claim-by-claim spot checks against landed code:

- **endpoints.md contract block** vs `Universal_Controller.java:93-120`:
  both `@PostMapping` on the `EndPointModule` constants, identical
  `Request-Maker-Id`/`Auth-Clear-Key` header + `dataBaseName`/`collectionName`
  query-param + `@RequestBody TimeRangeScanRequest` binding, `AuthHashSupport`
  short-circuit before the service call. `TimeRangeScanRequest` fields
  (`timeField`, boxed `Long fromInclusive`/`toExclusive`, `Integer limit`,
  `String cursor`) match the documented table exactly, including the
  absent→ERROR boxed-Long semantics.
- **universal-repository.md scan/index section** vs
  `Universal_RepositoryImpl.java:453-630`: shared `scanByTimeRange` core,
  `pageSize+1` probe, `(timeField,_id)` total-order sort and strictly-after
  resume predicate, success-only `ensuredScanIndexes` cache
  (put only after `createIndex` succeeds, lines 592-597), failure →
  `EXCEPTION` never cached, never-unindexed, synchronous first-hit,
  unbounded caller-keyed cache, ~64-index cap, `TIME_FIELD_PATTERN`
  `^[A-Za-z_][A-Za-z0-9_.]*$` + `_id`/`..`/edge-dot rejections,
  `UNIVERSAL_SCAN_PAGE_SIZE_CEILING = 10000` (line 67), cursor codec
  Base64-url `"<lastTimeUs>:<lastId>"` split on first `:` — all accurate.
- **performance-module.md + env examples** vs
  `InfraPlanePerformanceModuleBuilder.java`: parse at `:44`/`:45`,
  all-or-nothing `<= 0` checks at `:58`/`:63` — the doc's line cites
  (`:45` parse, `:63` check; batch `:44`/`:58`) are exact, including the
  stale `:55`→`:58` correction. Knob name/default/`>=1` correct; module
  field/getter/ctor matrix already verified in ip-01/ip-08 reviews.
- **Envelope caveats** (endpoints.md + guarantees-registry): both boundary
  caveats documented per review-ip-07 adjudication — Spring `@RequestBody`
  deserialization → HTTP 4xx/5xx outside the envelope, and
  `ProcessingResult.error(x.getLog())` → `logStatus=ERROR` envelope downgrade
  described accurately as the repo-wide idiom (true status still logged at
  construction). Matches the non-blocking recommendation in review-ip-07.
- **Presets**: all 9 `docker/env-presets/*/infra-plane.env` got explicit
  `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE` values consistent with the preset
  family's existing convention (every preset sets explicit values for all
  knobs, e.g. minimal `BATCH=500`→`SCAN=2000`; performance `BATCH=2000`→
  `SCAN=5000`, matching its throughput-tuning theme and the corrected
  all-or-nothing comment). `env-presets/README.md` performance row updated
  ("caches/batch/scan pages"). App-env profiles (dev 500, balanced 2000,
  memory-bound 500) each carry a rationale row in the sibling `.md`.
- **Frozen `docs/2.0.0/` tree**: changes were NEEDED, not gratuitous —
  evergreen `performance-module.md` links to the new
  `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE.md` argument page (link check would
  fail without it), and the falsified counts (37→39 endpoints, universal
  10→12, "three"→"four" knobs) required correction. Frozen tree is exempt
  only from freshness footers; no footers were added — correct. New
  argument page content verified against code (type `>= 1`, default 1000,
  `<= 0` fails whole build, 10000 clamp, `$ iperf-stats` row).
- **guarantees-registry.md**: two new `covered` rows cite
  `UniversalScanRepositoryTest` (29 `@Test`s), `UniversalScanCursorTest`
  (10), `UniversalServiceScanTest` (7), `UniversalControllerScanTest` (7) —
  counts verified by grep; authz/envelope gap bullets amended honestly
  (scan paths covered, rest still `partial`); `$ iperf-stats` row lists four
  knobs.
- **Consistency fixes**: 17→18 variable counts across
  configuration.md / reference README / onboarding / getting-started /
  docker.md; "ten"→"twelve" universal ops; "three"→"four" knobs across
  terminal.md, module-orientation.md, module-security.md, saved-entities.md,
  result-statuses.md, expl/, docker env comments — all match landed code.
- **Footers**: every touched evergreen `docs/` page carries
  `**Last verified:** 2.0.0-beta-01 — 2026-12-21` (spot-verified in diffs).

## Findings

No blocking findings.

## Non-blocking observations

1. `universal-repository.md` says the ids variant "projects `_id` **and**
   `timeField`" — the code calls only `Projections.include(timeField)`;
   `_id` rides MongoDB's default inclusion. Semantically correct as
   documented (the `_id`+`timeField` pair is what the cursor needs), just
   looser phrasing than the projection call. Cosmetic.
2. The new argument page's "Used by" row says the knob is consumed "via
   cached `InfraPlanePerformanceModule.resolve()`" — the actual path is the
   `performanceConfig()` lazy cache (`Universal_RepositoryImpl.java:643-649`)
   which resolves once; consistent with sibling pages' phrasing level.
   Cosmetic.
3. `docs/2.0.0/usage/rest-api.md` retains the pre-existing "stale
   `// TEMPORALLY NO SECURE LAYERS` comment" note — unchanged by this step,
   correctly left as-is (the comment itself is a code-side matter).

## Follow-up

No further review pass required. Step is ready for the `verify` stage
(cross-repo `clean verify` + docs gates).
