# Critic verdict — ROUND-3 final focused re-review (dependency graph + PLAN text only)

- **Lens:** dependency-graph correctness + PLAN.md §5/§9/§10 text consistency (round-3 scope per both r2 critics; no re-audit)
- **Plan reviewed:** `plan/infra-audit-hardening/` r2 — `sections/step-decomposition.md`, `sections/remediation-design.md`, `PLAN.md`; r2 verdicts `reviews/r2-sizing-contracts-critic.md`, `reviews/r2-completeness-ecosystem-critic.md`
- **Verdict:** `CHANGES_REQUESTED` — all explicitly-named r2 findings are resolved and the universal cluster is correctly serialized, but the same missed-edge defect class survives in three residual file-sharing pairs (one concrete, two conditional/semantic), plus one new PLAN §10 group-listing inconsistency introduced by the st-10 move.

## r2 findings disposition (all verified resolved)

| r2 finding | Status | Evidence |
|---|---|---|
| Universal-cluster missing edges (sizing #1, completeness #1) | **Resolved** | Linear chain verified edge-by-edge: st-12 `depends_on` incl. st-09 (:334); st-13 incl. st-12 (:348); st-33 incl. st-13 (:364); st-29 incl. st-33 (:420); st-22 incl. st-29 (:480); st-16 incl. st-22 (:496). Every pair among {st-09,12,13,33,29,22,16} is ordered directly or transitively; st-22↔st-16 edge correctly reversed (st-16 deps st-22, st-22 does NOT dep st-16 — :480/:496, status-note :489). |
| st-05→st-04, st-10→st-04 (shared `MongoDBSetter.java`/`SavedEntitiesExecutor.java`) | **Resolved** | st-05 `depends_on: [st-04, st-07]` (:290); st-10 `depends_on: [st-04]` (:184). st-11 also correctly deps `[st-04, st-05]` (:320). |
| st-02→st-01+st-08 (shared `ServiceReports_Service.java`/`ServiceReports_RepositoryImpl.java`) | **Resolved** | st-02 `depends_on: [st-01, st-08]` (:260). |
| st-12→st-09 edge | **Resolved** | st-12 `depends_on` includes st-09 (:334). |
| No non-blocked step depends on a BLOCKED step | **Resolved** | Audited every `depends_on`: st-17 `[st-04,st-14,st-18,st-23]`, st-19 `[st-04,st-17]` (itself BLOCKED), st-20 `[st-04,st-07,st-17]` (BLOCKED), st-16 `[st-09,st-13,st-33,st-29,st-22]` — all non-blocked. st-24/25/35/36/26/27/28 deps contain zero BLOCKED ids. Wave summary :666 confirms "No non-blocked step depends on any BLOCKED step." |
| st-26/st-36/st-28 landed-steps semantics | **Resolved** | Preamble rule defined once (:18-23); st-26 `depends_on` lists only non-blocked ids + explicit "BLOCKED steps included ONLY if they reach DONE" (:618); st-36 same (:589); st-28 transitive note (:647). |
| 12 coupled test files in st-04 | **Resolved — grep-verified** | `grep -rln "MongoDBModule\.[A-Z]" src/test` returns exactly the 12 files named at :276, including `SavedEntitiesReloadGuardTest.java` (see Finding 1 — this is the file that creates the residual collision). |
| AUTH_LOCKOUT ownership-table row | **Resolved** | Row present :96 — conditional st-20 ownership, "no rows exist unless the decision approves." |
| F8 disposition | **Resolved** | remediation-design.md:534-541 — explicit "accepted benign-by-design" disposition with rationale; st-15b noted as preserving semantics. |
| `empty()` non-null wording | **Resolved in both places** | remediation-design :337-351 ("NON-NULL holder with a NON-NULL `MongoDBConfig` whose fields are null/defaults" + non-null contract :347-351); st-03 :124 mirrors it ("NON-NULL holder whose `MongoDBConfig` is also non-null but carries null/default FIELDS"). |
| PLAN §9 stats list | **Resolved** | PLAN.md:145-153 now enumerates only: 7 builder knobs + 4 per-call stats rows (st-07), `tlsEnabled` (st-30), conditional `INFRA_PLANE_AUTH_LOCKOUT_*` (st-20), deferred Mongo pool, code-only bulk ordering, constants-not-knobs servlet caps — matches ownership table exactly. |
| PLAN §5 step count | **Resolved** | "37 step blocks (36 ids st-01…st-36, st-15 split into st-15a/b)" — `grep -c "^### Step"` = 37. Accurate. |

## Findings (severity-ordered) — all in-scope (dependency graph / PLAN text)

### 1. MEDIUM — st-04 ↔ st-15b share `SavedEntitiesReloadGuardTest.java` with no ordering edge

- **Location:** st-04 `touches` (:276) explicitly lists `execution/SavedEntitiesReloadGuardTest.java` among its 12 coupled test files (it references removed `MongoDBModule.*` statics). st-15b `touches` (:407) lists `T/execution/SavedEntitiesReload*Test.java` — a glob that matches `SavedEntitiesReloadGuardTest.java` plus `SavedEntitiesReloadTaskTest.java`/`SavedEntitiesReloadWorkloadTest.java` (all three verified on disk under `src/test/.../execution/`).
- **Evidence:** st-15b `depends_on: [st-15a, st-06]`; st-15a → `[st-08, st-14]` → st-08 → `[]`; st-06 → `[st-07]` → `[]`. **No path reaches st-04** (`depends_on: [st-03]`). Both steps can be dispatched concurrently onto the same test file — the exact defect class r2 finding 1 was filed for, surviving because the collision hides inside a glob.
- **Required correction:** add `st-04` to st-15b `depends_on` (cheap — st-04 is non-blocked and lands early; no stall cost), or narrow st-15b's glob to exclude `SavedEntitiesReloadGuardTest.java` and record that st-04 owns it. Update the Group B wave line (:664) accordingly.

### 2. MEDIUM-LOW — st-19 ↔ st-15a share `Tokens_RepositoryImpl.java` unordered (BLOCKED step can land early)

- **Location:** st-15a `touches` (:393) includes `M/repositories/implementations/{Services,Configs,ServiceReports,Tokens}_RepositoryImpl.java` (adds `fetchByIds`). st-19 `touches` (:512) includes `M/repositories/implementations/Tokens_RepositoryImpl.java` ("read-side only unless D5=hashed").
- **Evidence:** st-19 `depends_on: [st-04, st-17]` → st-17 → `[st-04, st-14, st-18, st-23]` — the chain reaches st-14/st-08 but **never st-15a**. st-19 is BLOCKED on D5; per the plan's own semantics a resolved decision lets it land while st-15a is in flight → same-file race on `Tokens_RepositoryImpl.java`. This is the r2 "edge direction" pattern: the BLOCKED step should carry the extra dependency so safe work is never stalled.
- **Required correction:** add `st-15a` to st-19 `depends_on` (st-19 is already gated; zero stall cost), or record an explicit carve-out that st-19's repository touch is verify-only and escalates on edit.

### 3. LOW — PLAN §10 group lists contradict step-decomposition: st-10 shown in Group A, absent from Group B

- **Location:** PLAN.md:164-165 lists Group A as "st-01, st-03, st-07, st-08, st-09, **st-10**, st-21, st-31, st-32, st-34"; PLAN.md:166-168 Group B omits st-10 entirely.
- **Evidence:** step-decomposition places st-10 in Group B — `depends_on: [st-04]` (:184) and wave guidance :662 explicitly says "st-10 moved to Group B: shares `SavedEntitiesExecutor.java` with st-04" and excludes it from the Group A list (:662). PLAN §10 was not updated when the st-10 edge was added in r2 — a reader of PLAN alone gets the wrong parallel-safety picture (st-10 in "parallel-safe" Group A while depending on Group-B st-04).
- **Required correction:** move st-10 from the PLAN §10 Group A list to the Group B list (after st-04).

### 4. LOW — st-23 ↔ st-35: service-test step not serialized after the pagination step it partially certifies

- **Location:** st-23 `touches` (:450) `T/services/` + `T/controllers/` (new pagination tests for `Configs`/`ServiceReports` services); st-35 `touches` (:575) `T/services/{Configs,Services,Tokens,ServiceReports,Base}Service*Test.java`.
- **Evidence:** st-35 `depends_on: [st-01, st-02, st-08, st-14, st-15a, st-18]` — no st-23, and st-23 does not dep st-35. st-23 changes `fetchOwnedList` behavior (additive `?limit=&cursor=`) in the same service classes st-35 writes deny+happy tests for; its new test files can collide with st-35's `*Service*Test` glob, and st-35's "landed behavior" mandate arguably includes st-23's landed params. Lower probability than Findings 1-2 (both create new files; Group C normally runs after Group B), but formally unordered under the plan's own rule.
- **Required correction:** add `st-23` to st-35 `depends_on` (non-blocked, no stall cost), or state in st-35 that st-23-owned test files are excluded from its glob.

### 5. LOW (conditional) — st-20's alternative `SpringBootApplicationRunner.java` touch can collide with st-31

- **Location:** st-20 `touches` (:527) "`M/modules/SpringBootApplicationRunner.java` **or** WebMvcConfigurer registration"; st-31 `touches` (:214) `M/modules/SpringBootApplicationRunner.java`.
- **Evidence:** if the st-20 implementer picks the runner-registration site, it edits a file st-31 owns with no edge (st-20 deps `[st-04, st-07, st-17]`). st-20 is BLOCKED so the window only opens if D4/D8 resolves early — same pattern as Finding 2.
- **Required correction:** either add `st-31` to st-20 `depends_on`, or constrain st-20's touch to a new `WebMvcConfigurer`/`@Configuration` class (new file, no shared-file risk) and record the runner site as st-31's.

## Verified-clean spot checks (no issues found)

- **File existence:** `Universal_{RepositoryImpl,Service,Controller}.java`, `MongoDBSetter.java`, `ServiceReports_{Service,RepositoryImpl}.java` all exist at the cited paths.
- **Transitive ordering is acceptable:** the plan's semantics require listed deps to be DONE; indirect ordering via dep chains (e.g. st-22 after st-12 via st-13→st-12) satisfies serialization — no finding.
- **Group C internals:** st-24 deps `[st-02,st-06,st-14,st-32]` cover its `T/security`/`T/tools` surfaces (st-32 owns `ValidateActionTest.java` which st-24 also lists — edge present); st-25 deps `[st-04,st-06,st-10,st-29]` cover the jcstress surfaces; st-36 deps include st-21/st-22/st-23/st-29/st-30/st-31/st-33 covering every `T/` area it sweeps.
- **No new contradictions:** PLAN §5/§9 now match the step file; the only PLAN-vs-steps drift found is Finding 3.

## Open questions / unverified assumptions

- Whether the orchestrator treats `touches` globs (st-15b's `SavedEntitiesReload*Test.java`, st-23's `T/services/`) as literal file claims or intent-level hints — Findings 1 and 4 assume the strict reading the r2 critics applied; if the convention is intent-level, downgrade both to notes and instead require the narrower interpretation be stated once in the preamble.
- st-19's "read-side only" repository touch may in practice be verify-only; Finding 2's cheap fix (dep edge) is recommended regardless because it costs nothing while st-19 is BLOCKED.

## Required before approval

1. Add the st-04→st-15b ordering edge (or narrow the glob) — Finding 1.
2. Add st-15a to st-19 `depends_on` (or carve out verify-only) — Finding 2.
3. Fix PLAN §10 Group A/B lists for st-10 — Finding 3.
4. Add st-23 to st-35 `depends_on` (or record glob exclusion) — Finding 4.
5. Resolve st-20's runner-site ambiguity vs st-31 — Finding 5.

All corrections are edge/text edits only — no re-research needed. A focused round-4 pass over `depends_on` lines + PLAN §10 should suffice; if the planner prefers, Findings 4-5 may be downgraded to recorded carve-outs in the same revision.
