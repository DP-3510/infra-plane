# Critique — qre-patterns-rollout (infra-plane), Round 2

- Lens: step sizing + contract implementability + verification realism + dependency correctness (incl. external core-alignment gates)
- Date: 2026-12-13
- Plan reviewed: `plan/qre-patterns-rollout/PLAN.md` STATUS IN_REVIEW (r1-revised) + `sections/01–06`, `research/*`, `STATUS.md`
- Prior verdict: `reviews/critic-sizing-verification.md` (CHANGES, F1–F5)
- Verdict: **APPROVE**

## Resolution status of prior findings

### F1 (BLOCKER) — RESOLVED

q01 is now correctly specified as a **dependency swap, not a deletion**:

- `sections/06-residual-build-docs.md` §1 rewritten: starter→`org.mongodb:mongodb-driver-sync` with the false "transitive via core" claim explicitly corrected; core-alignment's `mongodb-driver-sync`-only decision (`plan/core-alignment/PLAN.md:14`) is cited as the intent this step completes.
- BOM-managed claim **verified**: `spring-boot-dependencies-4.2.0.pom:3452-3454` imports `mongodb-driver-bom` (`${mongodb.version}` = 5.13.0, :152) into dependencyManagement — no `<version>` needed. Parent chain `infra-plane/pom.xml:8-13` → `spring-boot-starter-parent` 4.2.0 confirmed.
- Acceptance is now executable and I ran it: `mvn -B -ntp -f infra-plane/pom.xml dependency:tree -Dincludes=org.mongodb` works and confirms `mongodb-driver-sync:5.13.0` + `mongodb-driver-core` currently arrive only via `spring-boot-starter-data-mongodb` (`:55-58`). Post-swap, `dependency:tree -Dincludes=org.springframework.data` → 0 hits and `clean verify` prove the swap.
- PLAN.md §2/§5/§10 updated consistently ("starter is the SOLE provider", "q07 adds NO pom edits").

### F2 (HIGH) — RESOLVED

The cached-resolution contract is now specified in all three places it matters:

- `sections/03` new §3.5 defines the rule: resolve once, cache in `volatile`; `resolve()` stays the uncached WARNING+defaults resolver; benign first-use race documented.
- `sections/02` §3.3 gives the exact idiom for `Universal_RepositoryImpl` (`private volatile` instance holder — fine, `@Repository` singleton) and `sections/04` §2.1 for `Saved*` (`private static volatile` + static accessor).
- q04 goal + acceptance ("`resolve()` appears only inside a cached `performanceConfig()` accessor, not inline per call") and q05 acceptance ("`private static volatile InfraPlanePerformanceConfigurations` holder per class") make it checkable, not advisory. PLAN §7 module contract repeats it.
- The motivating evidence is real: `ModuleManager.getAdditionalModules` logs 2× INFO per call (core `ModuleManager.java:266-278`, verified r1); `SavedServices.tryToClear` confirmed invoked on access paths (`SavedServices.java:20-30` body verified; `60_000 * 10` hardcode at :24 verified).

### F3 (MEDIUM) — RESOLVED

`sections/02` §3.2 now has a per-op merge table that preserves existing driver calls verbatim per chunk:

- `placeMany`/`replaceManyById`: per-chunk `bulkWrite(models, new BulkWriteOptions().ordered(false))`, static success messages unchanged — verified against source (`Universal_RepositoryImpl.java:199-205`, `:253-262`; messages "Successfully placed many data." / "Successfully replaced many data by id." confirmed).
- `removeManyById`: per-chunk `deleteMany`, summed `getDeletedCount()` into the same `"Successfully removed many data by id, [<total>]."` shape — verified at :308.
- `checkExistanceManyById`: prefill-false-for-all-ids + set-true-per-found-doc — verified matches existing two-pass logic (:76-90).
- `fetchManyById`: `addAll` per chunk, driver-order semantics documented.
- The `replaceManyById` subtlety is caught correctly: existing code interleaves `_id` validation with model-building in ONE loop before `bulkWrite` (:255-262); the plan explicitly requires validating ALL bodies upfront before the chunk loop so chunk 1 cannot commit before a later chunk's validation fails. This is the right call and a fresh implementer could miss it without the note.
- Residual chunk-boundary partial-failure delta is honestly recorded as new **OQ-8** (PLAN §13) requiring sign-off rather than silently absorbed — exactly what r1 asked for.

### F4 (LOW) — RESOLVED

PLAN §12 now states the precondition explicitly: `.gitignore` does NOT yet ignore `plan/`, the ignore lands via core-alignment `s01-root-files`, and **`git check-ignore plan/` must be run before the first commit** with a defined fallback (add `plan/`+`*.env` as first commit, or wait). Verified on disk: `git check-ignore plan/` exits 1 today — the gate is real, not hypothetical.

### F5 (LOW) — RESOLVED

q07 `touches` is now only `[infra-plane/src/test/java/**]`; acceptance states "q07 adds NO pom edits and inherits s06-02's JUnit5/test-starter deps", and the gate-waiver path (OQ-7) now carries an explicit escalation clause: "this step must first create the full test infrastructure itself … escalate/split at that point rather than silently absorbing s06-02's scope." The contradiction is gone and the waiver cost is honestly priced.

### Count/citation fixes — VERIFIED

- Exactly 5 chunked ops with decl lines :63/:124/:188/:243/:295 — structure verified (`checkExistanceManyById` @Override :62/decl :63, `fetchManyById` :124 area, `placeMany` :188, `replaceManyById` :243, `removeManyById` :295); `fetchAll` (:145) consistently labeled explicit non-goal (PLAN §2/§3, sections/02 §1/§5).
- `Universal_Controller.java:41` `chekExistanceById` misspelling and 41 `toSha256` sites re-verified (`grep -c` = 41).
- OQ-2 resolution is consistent across PLAN §13 (resolved log), `sections/01` §4 matrix row ("DECIDED — document, don't ask"), and `sections/02` §3.2 merge rules. OQ-5 NOT-ADOPTED is consistent across PLAN §13, `sections/01` §4, `sections/04` §3.

## New issues introduced by the revision — none blocking

- **OQ-8 (new)** is well-formed: correctly identifies that N-chunk fail-fast skips chunks k+1..N where today's single server-side op attempts the whole set; `ProcessingResult` outcome identical; framed as an approval-gate sign-off, not hidden scope. Correct handling.
- **OQ-2/OQ-5 resolutions** are plan-level decisions with recorded rationale; both are the conservative option (preserve driver-order semantics class; avoid security-semantics risk of negative caching). Sound.
- `docs/1.5.1/arguments/` does not exist yet (`ls` confirms) — correctly owned by core-alignment s05-02b with q08 gated; no dangling path.
- Wave parallelism re-checked after q07's pom touch removal: q01 (pom) vs q07 (`src/test/**`) no longer share a file — `touches` sets remain disjoint across q01/q02/q03/q06.
- `dependency:tree -Dincludes=<groupId>` syntax verified working (ran it against the live pom).

## LOW (non-blocking observations)

1. `STATUS.md` now contains **two `## Critique log` headings** (lines 49 and 73) — the r1 planner appended a second section instead of merging. Cosmetic; future STATUS updates should consolidate. Not a plan defect.
2. q03 acceptance "Boot with invalid `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` logs WARNING and continues on defaults (manual smoke or q07 unit coverage)" leans on q07, which is BLOCKED-pending `core-alignment:s06-02`. Acceptable since q03 also has the `clean compile` gate and the WARNING path is specified in §5, but if s06-02 is waived/descoped the boot-smoke evidence should be run manually once — worth a one-line note at execution time, not a plan change.

## Sizing / dependency / verification re-check (unchanged verdicts)

- **Sizing**: no step requires design invention a fresh-context agent can't do in one session. q04 remains the largest (one file + one helper, fully specified per-op rules incl. the upfront-validation trap); q06 retains its documented per-controller split escape hatch; q07's waiver escalation is now explicit. No splits required.
- **Dependencies**: `q04→core-alignment:s03-03` (same-file textual conflict — verified r1), `q07→s06-02`, `q08→s05-02b` all correct; internal chain `q03→{q04,q05}→q07`, `q03→q08` minimal. No new edges introduced by revision.
- **Verification**: canonical `mvn -B -ntp -f infra-plane/pom.xml clean verify` matches CI (`.github/workflows/ci.yml:50`, verified r1); new q01 `dependency:tree` greps are real and runnable (executed); static greps all target verified strings.
- **Publication**: 8 commits mapped 1:1 to steps, concern-ordered, `impr` collision + `git check-ignore` precondition both explicit; push-only-on-request honored.

## Verdict justification

Every r1 finding is resolved with repo-verified evidence, the revision introduced no new blocking defects, and the lens's three pillars (sizing, dependencies, verification/publication) all pass. The plan is ready for the user approval gate with OQ-1/OQ-3/OQ-4/OQ-6/OQ-7/OQ-8 awaiting decisions.
