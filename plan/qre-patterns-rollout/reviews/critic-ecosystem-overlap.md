# CRITIC VERDICT — ecosystem correctness + completeness + overlap-resolution soundness

- Lens: ecosystem correctness, plan completeness vs research applicability map, overlap-resolution
  matrix accuracy vs `plan/core-alignment/`, wire-compat soundness, perf-config consumer reality,
  open-question triage.
- Plan reviewed: `plan/qre-patterns-rollout/` @ 2026-12-13 (PLAN.md STATUS: IN_REVIEW +
  sections/01–06 + research/{infra-plane-current-state,qre-pattern-catalog}.md), cross-checked
  against `plan/core-alignment/{PLAN,STATUS,sections}` and live code on `dev` @ `437a6d9`.
- Verdict: **CHANGES**

## Findings (by severity)

### F1 — HIGH — `placeMany` chunking smuggles a write-semantics change under "wire-compatible"

- Plan location: `sections/02-bounded-remote-operations.md` §3.2 step 3 ("`placeMany`: sequential
  `insertMany(ordered=true)` per chunk — preserves global insert order and existing error
  semantics"); echoed in PLAN.md §2/§6/§7 ("wire-compatible … signatures and envelope unchanged").
- Evidence: `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Universal_RepositoryImpl.java:205`
  — current impl is `bulkWrite(operations, new BulkWriteOptions().ordered(false))` over
  `InsertOneModel`s, result ignored. `replaceManyById` uses the same `ordered(false)` bulkWrite
  (:262). `removeManyById` uses `deleteMany(in(...))` (:306).
- Why it is wrong:
  1. `ordered(false)` → per-chunk `ordered(true)` **changes partial-failure semantics**: today a
     bad document does not stop later documents in the same bulk op; ordered chunking aborts the
     rest of the chunk at the first failure, and earlier chunks are already committed — a different
     partial-write surface for SDK clients.
  2. "Preserves global insert order" is false: unordered bulkWrite does not guarantee insertion
     order today; `ordered(true)` *introduces* a new ordering guarantee. That may be an improvement,
     but it is a behavior change, not preservation.
  3. `insertMany` vs `bulkWrite(InsertOneModel)` also changes error-reporting shape
     (`BulkWriteException` details differ), which surfaces through the `ProcessingResult.error`
     log text clients/operators may match on.
- Required correction: either (a) chunk with per-chunk `bulkWrite(models, new
  BulkWriteOptions().ordered(false))` — identical semantics to today, only bounded — and keep the
  "result-equivalent" claim honest; or (b) keep `insertMany(ordered=true)` but explicitly record
  the ordering/partial-failure semantic change as an accepted deviation requiring user sign-off
  (same treatment q06 gives its error-path tightening, sections/05 §2.2). Apply the same check to
  `replaceManyById` (`ordered(false)` bulkWrite → keep unordered per chunk). Update
  `sections/02` §3.2 and PLAN.md §6 wording so "wire-compatible" does not overclaim.

### F2 — MEDIUM — `q08` docs paths/layout contradict core-alignment `s05-02b` structure

- Plan location: PLAN.md step `q08` touches
  `docs/1.5.1/arguments/INFRA_PLANE_*.md` (flat); `sections/03` §6.
- Evidence: `plan/core-alignment/sections/05-docs-examples-deployment.md:501-507` — `s05-02b`
  writes infra-plane env pages under `docs/1.5.1/arguments/infra-plane/**` (subdirectory per env
  family) **and** updates `docs/1.5.1/arguments/README.md` index; `:102` confirms the
  `arguments/infra-plane/` group is the designated home for infra-plane-owned vars (MONGO_DB_*,
  INFRA_PLANE_TERMINAL_DAEMON, etc.). On disk `docs/` currently holds only `docs/README.md` — the
  whole tree is pending s05-01/s05-02.
- Why it matters: `INFRA_PLANE_*` perf vars are infra-plane-owned env vars; flat
  `arguments/INFRA_PLANE_*.md` pages would sit outside the group layout s05-02b establishes, and
  the plan's touches omit `arguments/README.md`, so the index would never list the new vars —
  an incomplete docs deliverable and a format mismatch with the sibling `MONGO_DB_*` pages q08
  claims to match.
- Required correction: change q08 outputs/touches to `docs/1.5.1/arguments/infra-plane/INFRA_PLANE_*.md`
  (three pages) **plus** `docs/1.5.1/arguments/README.md` (index rows), and fix the acceptance grep
  to match the subdirectory layout.

### F3 — MEDIUM — op-count and line-citation errors in q04 acceptance and evidence

- Plan locations: PLAN.md step `q04` title ("the five many-ops + checkExistanceManyById") and
  acceptance ("`chunkRanges` … used by all 6 ops"); PLAN.md §3 line 60
  (`Universal_RepositoryImpl.java:63,124,145,188,243,295`); `sections/01-overlap-resolution.md` §2
  last-but-one row (`:82,134,150,188,243,295`); `sections/02` §1 table.
- Evidence: `Universal_RepositoryImpl.java` — chunkable caller-sized ops are exactly **5**:
  `checkExistanceManyById` (:63), `fetchManyById` (:124), `placeMany` (:188),
  `replaceManyById` (:243), `removeManyById` (:295). `fetchAll` (:145/:150) is explicitly a
  non-goal (sections/02 §5, OQ-1). There is no sixth "many-op".
- Why it matters: "all 6 ops" in acceptance is unverifiable as written (only 5 call sites will
  use `chunkRanges`); the two docs cite different line numbers for the same ops (method-decl
  lines vs inner `find(in(...))` call lines :82/:134/:150) without saying which convention is
  meant; PLAN §3's six-number list silently includes `fetchAll:145`, which q04 does not touch —
  confusing scope evidence.
- Required correction: state "5 ops" consistently; either drop `fetchAll` from the PLAN §3
  unbounded-ops list or label it explicitly as fetchAll-evidence-not-q04-scope; pick one line-ref
  convention (method declarations) across PLAN §3, sections/01 §2, sections/02 §1.

### F4 — LOW — `BatchingSupport.chunkRanges` reintroduces the unchecked-`getData()` anti-pattern q06 removes

- Plan location: `sections/02` §3.1/§3.2 — helper returns `ProcessingResult<List<int[]>>`;
  repository loop is `for (int[] range : BatchingSupport.chunkRanges(...).getData())`.
- Evidence: same unchecked `.getData()` shape q06 sweeps out of controllers
  (sections/05); `batchSize <= 0` is the only error path and the config builder "guarantees > 0"
  — i.e., the error branch is near-dead yet still unchecked at the call site.
- Required correction: either handle the result explicitly in the repository (two lines, same
  pattern as every other repo method) or justify in the section why a pure index-range helper
  may return `List<int[]>`/throw-free directly. Do not leave `.getData()` unchecked in new code
  in the same initiative that removes 41 instances of it.

### F5 — LOW — matrix misses two file-overlap edges (pom.xml, Saved*.java) — currently harmless but should be recorded

- Plan location: `sections/01-overlap-resolution.md` §2–§3 ("gates apply only where files
  genuinely overlap").
- Evidence:
  - `q01`/`q07` touch `infra-plane/pom.xml`; core-alignment `s02-pom` (pom rewrite) and `s06-02`
    (test deps) are PENDING in STATUS though satisfied on disk. If either ever re-executes,
    q01's dep removal and q07's test deps collide. The matrix records the *dependency decision*
    absorb but not the pom-file overlap class.
  - `q05` rewrites all four `tools/saved_entities/Saved*.java`; core-alignment `s04-02` lists
    the same four files in touches (`plan/core-alignment/sections/04-output-tools-and-commands.md:316`
    — "imports only; optionally expose count/activity helpers"). Helpers (`keySet()`,
    `lastActivityList()`) already exist on disk (`SavedServices.java:52,56`), so real conflict
    risk is low — but §3's own rule says gates apply wherever files genuinely overlap, and this
    pair is unrecorded.
- Required correction: add one matrix row/note covering "pom.xml touched by q01/q07 vs
  core-alignment s02-pom/s06-02" and "Saved*.java touched by q05 vs s04-02" — both resolvable
  under the same OQ-7 desync ruling, but they must be written down so the gate logic is complete.

### F6 — LOW — minor citation drift

- `Services_Service.java:21` cited for impl-injection; the field is at :19 (ctor :25-29).
  `research/…current-state.md` §2.9 already says :19-29 — align the plan cites.
- `research/infra-plane-current-state.md` §2.1 cites migration range `437a6d9..537c7b9`, but
  `437a6d9` is HEAD and `537c7b9` is an *older* merge — the range is inverted/meaningless;
  the substantive commits (`dd9109f`, `bd91f23`, `35df687`) are real and verified. Cosmetic.

## What verified clean (why this is not a blanket rejection)

- **Overlap matrix is otherwise accurate.** Every DEFER row checked against core-alignment
  PLAN/STATUS/sections: s04-02 stats commands (PLAN.md:103, sections/04), s04-03 progress
  (`L2AppStarterImpl` already uses core `TerminalProgressRunner` — verified :37-45), s06-02/s06-02a
  test infra + impl-injection (`Services_Service.java:19`, zero `src/test` — verified),
  s03-01 `INFRA_PLANE_TERMINAL_DAEMON` (`Main.java:43` `initTerminal()`, env absent — verified),
  s03-03 `replaceById` INFO bug (`Tokens_RepositoryImpl.java:222` — verified verbatim),
  s05-02b docs gate. No core-alignment item is double-planned; the two ABSORB rows are real
  residual gaps (pom.xml:55-58 starter dep with zero `org.springframework.data` imports —
  verified; STYLE_GUIDE.md:136/:218 stale core refs — verified).
- **Residual-scope factual claims all verified**: 41 `toSha256` sites across exactly the 5 named
  controllers (grep count = 41); four `Saved*` classes hardcode `60_000 * 10` at :24 each;
  unbounded `find().into()`/`in("_id", ids)` sites confirmed; `Universal_Controller.java:24`
  `// TEMPORALLY NO SECURE LAYERS` confirmed.
- **Perf-config design is sound**: trio shape matches QRE `SimulationPerformanceConfigurations`
  (catalog §2.3) including static `resolve()` fallback; all three `INFRA_PLANE_*` knobs have real
  consumers (no orphan knobs — the catalog §4 orphan-knob warning is avoided); defaults preserve
  behavior (TTL 600 000 = `60_000*10`; `-1` unlimited; batch 1000 is result-equivalent);
  `Environment.parseLong/parseInt` two-arg forms and `ModuleManager.addAdditionalModule → boolean`
  verified in core catalog §2.1; wiring point `AdditionalDataLoadController_Impl.loadEnvDataWithResult`
  is real and `environment` field exists; keeping the 4-step progress is correct (verified
  `L2AppStarterImpl` `l2-bootstrap`, 4).
- **Completeness vs applicability map**: every APPLIES/APPLIES-ADAPT row is either owned (q03/q04/
  q05/q06/q07), correctly deferred to its core-alignment owner, or recorded as a conscious
  non-adoption (§4). No APPLIES row was dropped silently; negative caching and `fetchAll` caps are
  explicitly recorded rather than forgotten.
- **Wire-compat mechanism is structurally right**: `Universal_RepositoryInt` untouched, envelope
  untouched — the only leak is F1's write-semantics drift, which is fixable without redesign.

## Open questions — triage

- **Genuinely user decisions (keep)**: OQ-1 (`fetchAll` bounding = wire-contract change),
  OQ-3 (`MAX_SIZE` default hardening trade-off), OQ-4 (`TEMPORALLY NO SECURE LAYERS` intent),
  OQ-6 (shared `impr` branch ordering), OQ-7 (core-alignment STATUS-vs-disk desync — gates hinge
  on the user's ruling).
- **Plan could decide itself (recommend resolving at revision, not blocking)**: OQ-2 (result
  ordering) — current `$in` returns driver order and chunked merge preserves per-chunk driver
  order; there is no ordering contract to preserve, so "document, don't ask" suffices. OQ-5
  (negative caching) — already recorded NOT-ADOPTED with rationale; it is a non-goal, not a
  question needing an answer now.

## Verdict rationale

CHANGES — one HIGH finding (F1: unordered→ordered bulk-write semantics change mislabeled as
preservation) plus two MEDIUM completeness defects (F2 docs layout/index, F3 unverifiable
acceptance counts) that a planner revision must fix before user approval. Everything else in the
ecosystem/overlap lens verified accurate against both plan trees and live code.
