# st-14 review — Evict-before-write cache ordering in entity repositories (C3)

- Step: st-14 (implementation stage), review round 1
- Date: 2026-12-22
- Verdict: **CHANGES_REQUESTED**

## Evidence inspected

- `git status` / `git diff` (working tree; wave-gate `mvn clean verify` GREEN —
  orchestrator-reported, reviewer did not re-run mvn per step boundary).
- All four entity impls, write paths read in full:
  `repositories/implementations/{Services,Configs,ServiceReports,Tokens}_RepositoryImpl.java`
  (`place` ~:95-160, `replaceById` ~:139-230, `removeById` ~:185-260 per file;
  `Saved*.delete`/`Saved*.update` call ordering grep-verified against the Mongo
  op lines in every file).
- `tools/QuickEntitiesAccess.java` (full read — `fetch*` does
  `Saved*.getIfPresent` → `fetchById` → `Saved*.add`, :34-111).
- `tools/saved_entities/SavedServices.java` (read; the other three `Saved*`
  classes are structurally identical — same `getIfPresent`/`add`/`update`/
  `delete`/`tryToClear` semantics verified by grep).
- `git diff` of `src/test/.../repositories/WriteTestFakes.java`
  (`gateWrite`/`failNextWrite`/`setWriteHook`/`scriptedFailures`/`writeHook`).
- New file `src/test/.../repositories/EntityRepositoryCacheOrderingTest.java`
  (full read — 17 `@Test` methods counted).
- `plan/infra-audit-hardening/sections/step-decomposition.md` (`### Step st-14`),
  `sections/remediation-design.md` §C3 (:376-396), `research/concurrency-audit.md`
  F3 (:131-144), `STATUS.md` implementer note.

## What is correct (verified, not blocking)

- Ordering is right in all four impls: `Saved*.delete(id)` precedes
  `replaceOne`/`deleteOne` in `replaceById`/`removeById`; grep confirms no
  `Saved*.update`/`delete`/`add` call after any Mongo write on these paths.
- st-08 honest-write semantics intact: `matchedCount == 0` /
  `deletedCount == 0` → WARNING preserved in all four repos; `place` still
  catches `DuplicateKeyException` → WARNING *before* `Saved*.update`, so a
  rejected place cannot pollute the cache; validation/`collection()` failures
  return before the evict, so rejected writes do not spuriously evict.
- `place` keeps write-then-`Saved*.update` with the uncached-id no-op
  asymmetry documented in-code in all four impls (matches design C3).
- Failed/0-match writes leave the cache evicted → next `fetchById` repopulates
  from the DB; the 17-test suite proves evict-before-write via `writeHook`,
  failure self-heal via `failNextWrite`, no-rewarm, and the place asymmetry.
- `WriteTestFakes` additions are additive and per-instance
  (`scriptedFailures`/`writeHook` live on the `InMemoryCollection` state
  created fresh in `setUp`; `tearDown` clears hook + all four `Saved*`
  caches). `gateWrite` fires after `recordCall`, before the store mutation —
  scripted failure never reaches the store, hook observes true pre-write
  state. No sibling test consumes the new seams; null hook/null failure map
  makes `gateWrite` a no-op for existing tests → no regression to
  `EntityRepositoryWriteHonestyTest` or others.
- Style conforms: `ProcessingResult` discipline, WARNING-vs-EXCEPTION split,
  house comment style, no interface/signature changes.

## Findings (ordered by severity)

### 1. BLOCKING — read-through re-warm inside the evict→commit window re-caches the pre-write document; the "no post-commit window" comment is false and the residual is undocumented

Sequence, verified against `QuickEntitiesAccess.fetch*` (:40-52 etc.) and
`Saved*.add` (`SavedServices.java:152-164`, `add` inserts when the key is
absent — exactly the post-evict state):

1. `replaceById`/`removeById` calls `Saved*.delete(id)`.
2. A concurrent `QuickEntitiesAccess.fetch*(id)` misses the cache,
   `fetchById` reads the **pre-commit** DB document, and
   `Saved*.add(id, oldModel)` re-caches it.
3. The Mongo op commits. The cache now holds the **pre-write model
   post-commit**.

That stale entry then survives until idle-TTL eviction
(`INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS`, default 600000 ms —
`InfraPlanePerformanceModuleBuilder.java:42`), and `Saved*.getIfPresent` /
`contains` refresh `lastActivity` on **every hit** (`SavedServices.java:135,
122`), so a hot security-relevant entity under continuous authz traffic may
never go idle — ghost authorization can persist indefinitely (bounded only
by the size cap or a manual reload). This is precisely the authorization
staleness C3/F3 exists to remove.

Worse, for this interleaving the new ordering is a **tail regression** vs
the pre-st-14 write-then-update order: previously the stale window was
bounded by the commit→`Saved*.update` gap (µs–ms) because the old cache
entry absorbed fetches until the post-write update; now a single unlucky
fetch converts a µs-window into a TTL-scale (potentially indefinite)
residency.

The in-code comment in all four impls — *"the Saved* entry is dropped
BEFORE the Mongo op so no post-commit window exists where authz checks
still see the pre-write model"* — asserts the opposite of what the code
guarantees, and neither `remediation-design.md` §C3 nor the STATUS note
documents this residual (C3 lists only F14 check-then-act TOCTOU and
multi-instance invalidation).

Required remediation (implementer's choice, both parts needed):

a. Add an idempotent `Saved*.delete(id)` **after** the successful Mongo
   op (before the success return) in `replaceById`/`removeById` of all four
   impls. This evicts any entry re-warmed inside the evict→commit window,
   shrinking the residual to the narrow fetch DB-read→`add` straddle
   (comparable to the old update gap). Update the comment to state the
   honest bound: "evict before AND after the write; a read-through fetch
   straddling the commit may still cache the pre-write document until the
   next eviction/TTL — same class of residual as F14, documented."
b. Add a regression test that simulates the in-window fetch: inside
   `setWriteHook` (which fires pre-write), call `fetchById` + `Saved*.add`
   for the id, then assert the post-write cache state — with the
   post-write evict the entry must be absent; without it the test exposes
   the hole. At minimum for one repository, ideally all four (the suite
   already has the per-repo scaffolding).

If the orchestrator/design owner instead accepts the residual as-is,
the comment must still be corrected — it currently claims a guarantee the
code does not provide, which violates the repo's honest-documentation
discipline.

### 2. Non-blocking — replace-write-failure coverage asymmetry

`configReplaceWriteFailureLeavesCacheEmpty` exists only for configs;
services/tokens/serviceReports cover remove-failure self-heal but not the
`replaceOne` failure variant. The mechanism is identical across repos, so
this does not block, but adding the three missing variants would make the
suite symmetric.

### 3. Non-blocking — `gateWrite` also gates `findOneAndUpdate`

`WriteTestFakes.gateWrite` is invoked for `findOneAndUpdate` as well as
the four entity write ops. Harmless today (no test scripts a failure on
that name and hooks filter by method name), but worth a comment noting
the seam is intentionally generic.

## Verification evidence

- Ordering/count-check/place-asymmetry: verified by direct source
  inspection (file:line above), not by test execution.
- Concurrency hole in Finding 1: verified by tracing
  `QuickEntitiesAccess.fetch*` → `Saved*.add` and `Saved*.getIfPresent`
  lastActivity refresh; no test currently exercises the in-window fetch.
- `mvn clean verify` green: orchestrator-reported wave-gate (reused, not
  re-run).
- Implementer-reported javac + 33/33 runner pass: plausible and consistent
  with the inspected test code; not independently re-run.

## Required after fixes

Yes — a second review pass is required once Finding 1 is remediated
(post-write evict + honest comment + in-window-fetch test, or an explicit
orchestrator/design acceptance of the documented residual with corrected
comments).
