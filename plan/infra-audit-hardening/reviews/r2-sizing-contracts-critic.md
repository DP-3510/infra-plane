# Critic verdict — ROUND-2 focused re-review (sizing + contracts/verification lens)

- **Lens:** step sizing + dependency correctness + contract implementability + verification realism (round-2 re-review of r1 revisions only)
- **Plan reviewed:** `plan/infra-audit-hardening/` r1 — PLAN.md, `sections/{remediation-design,step-decomposition,verification-ops-publication}.md`, r1 verdicts in `reviews/*-critic-r1.md`
- **Verdict:** `CHANGES_REQUESTED`

The r1 revisions resolve most named findings (details in "Verified resolved" below), but the dependency-graph repair is incomplete: the revision added the specifically-flagged edges yet left a cluster of same-file step pairs unordered, and one new edge (st-22→st-16) re-introduces a decision-gate on safe work in the opposite of the optimal direction.

## Findings (severity-ordered)

### 1. MEDIUM — Missing `depends_on` edges: same-file step pairs still unordered after r1 repair

The plan's own `depends_on` semantics (step-decomposition.md:12-17) require any steps sharing `touches` files to be ordered. The r1 revision fixed the named pairs but missed these (all verified against the r1 `touches` lists):

- **Universal cluster** — `Universal_RepositoryImpl.java` / `Universal_Service.java` / `Universal_Controller.java` are touched by st-09, st-12, st-13, st-16, st-22, st-29, st-33. Ordered pairs exist for many (st-13 deps st-09/st-12/st-05; st-16 deps st-09/st-13; st-22 deps st-09/st-13/st-33/st-16; st-29 deps st-09/st-13; st-33 deps st-09/st-12), but these pairs have **no edge**:
  - **st-13 ↔ st-33** — both edit `Universal_Service.java` + `Universal_RepositoryImpl.java` (st-13: validation + no-match honesty; st-33: place pre-check removal). st-33 deps `[st-09, st-12]`; st-13 deps `[st-05, st-12, st-09]` — identical depth, can run concurrently.
  - **st-29 ↔ st-33** — both edit `Universal_Service.java` + `Universal_RepositoryImpl.java` (st-29 also `Universal_Controller.java`).
  - **st-16 ↔ st-29 and st-16 ↔ st-33** — all three edit `Universal_RepositoryImpl.java`. st-16 is BLOCKED on D6 but the plan's semantics explicitly allow blocked steps to land early if the decision arrives — exactly the r1 sizing finding-7 scenario, now with two more unblocked partners.
  - **st-22 ↔ st-29** — both edit all three universal files; st-22's dep chain never reaches st-29.
- **st-04 ↔ st-05** — both edit `M/setters/MongoDBSetter.java` (st-04 migrates `MongoDBModule.*` reads incl. `MongoCollectionFactory` region; st-05 adds the namespace cache to the same file). st-05 deps `[st-07]` only; st-04 deps `[st-03]` only.
- **st-04 ↔ st-10** — both edit `M/execution/SavedEntitiesExecutor.java` (st-04 migrates the `MongoDBModule` read at ~:97; st-10 rewrites `RunResultCollector` ~:315). No edge.
- **st-02 ↔ st-08** — both touch `ServiceReports_RepositoryImpl.java` (st-02's touch is conditional "verify-only unless fetchById shares state"). Low probability but unguarded.
- **st-09 ↔ st-12** — both edit `Universal_Service.java`; mitigated by wave separation (st-09 is Group A, st-12 is deep Group B) but formally unordered.

**Correction required:** add ordering edges for the pairs above (direction may follow file-region logic; e.g. st-33 after st-13, st-29 after st-33, st-16 after st-29/st-33, st-05 after st-04, st-10 after st-04). Cheapest global fix: order the universal cluster linearly st-09 → st-12 → st-13 → st-33 → st-29 → st-16 → st-22 (adjusting existing edges accordingly).

### 2. MEDIUM — st-22→st-16 edge direction gates safe work on decision D6; st-36 inherits the stall

- Location: st-22 `depends_on: [st-09, st-13, st-33, st-16]` (step-decomposition.md:473) + status-note (:482); st-36 `depends_on` includes st-22 (:581).
- Evidence: the r1 sizing critic required *an* ordering edge between st-16 and st-22 for the shared `Universal_RepositoryImpl.java`; the planner chose st-22→st-16. But st-16 is BLOCKED on D6 while st-22 (A1 count endpoint) is decision-independent. As written, st-22 — and transitively **st-36** (controller/EndPointModule tests) — cannot start until D6 resolves or the orchestrator explicitly defers st-22 (whose own note then stalls st-36). This re-creates the exact defect class r1 completeness findings 5/10 flagged: test/impl steps transitively gated on a decision they don't need.
- The strictly better direction is **st-16 depends_on st-22**: the same file serialization is achieved, st-22 and st-36 stay unblocked, and if D6 resolves while st-22 is in flight, st-16 (already blocked) simply waits — no new stall is introduced.
- **Correction required:** reverse the edge (st-16 `depends_on` += st-22; remove st-16 from st-22's `depends_on`), or explicitly justify the chosen direction and record that st-22/st-36 are decision-gated by design in PLAN §10.

### 3. MEDIUM-LOW — PLAN §9 knob/stats list still contradicts the corrected ownership table

- Location: PLAN.md §9 (:145-148) vs step-decomposition.md ownership table (:75-91) and remediation-design P7 (:652-657).
- Evidence: §9 still advertises "expected ~8" stats outputs including **Mongo pool** (explicitly DEFERRED in P7 and the ownership table), **bulk ordering** (code-only per D10/ownership table — "no knob"), and **servlet caps** (constants in `DEFAULT_PROPERTIES`, ownership table: "NOT builder knobs"). R1 completeness finding 7 required reconciling §9 with step outputs; the ownership table is now correct and authoritative, but PLAN §9 text was not updated — a reader of PLAN alone still expects knobs that will never exist.
- **Correction required:** rewrite §9 to enumerate only what steps deliver: 7 builder knobs (st-07) + 4 per-call env keys' stats rows (st-07) + `tlsEnabled` informational line (st-30); note Mongo-pool deferral and code-only bulk ordering explicitly.

### 4. LOW — st-26 `depends_on` literally lists BLOCKED steps with no declined-decision exit

- Location: st-26 `depends_on` (:610) includes st-16, st-17, st-19, st-20 — all BLOCKED on D1/D2/D4/D5/D6/D8.
- Evidence: `depends_on` semantics = "may start only after ALL listed steps are DONE". If the user declines a decision (e.g. rejects D1), st-17 never lands; the plan does not define whether a declined/cancelled step satisfies the dependency. Docs for already-landed safe work would stall behind a decision the docs don't strictly need (st-26 documents *landed* behavior; an unlanded allowlist simply isn't documented). R1 completeness finding 10 asked for "all landed impl steps" semantics; only the generic note (:14-17) partially covers it.
- **Correction required:** reword st-26's dependency rule to "all implementation steps that land" (or add explicit status-note: proceeds when remaining steps are either DONE or decision-declined), matching how st-28 should treat declined steps.

### 5. LOW — PLAN §5 step count wrong

- PLAN.md:102 says "30 steps (st-01…st-36, incl. st-15a/b split)". `grep -c "^### Step"` on step-decomposition.md = **37** step blocks (36 numbered ids, st-15 split into a/b). Fix the count (or state "36 numbered + split").

### 6. LOW — st-04 coupled-test-file count/names inaccurate

- st-04 says "8 coupled test files" then lists 10 names (:269); grep `MongoDBModule\.[A-Z]` over `src/test` returns **12 files** — `MongoStatusCommandTest.java` and `loaders/remote/AdditionalSecrets_LoaderTest.java` are not in the list. The acceptance grep (:273) covers `T/` so nothing would silently break, but `touches` should enumerate accurately per the same standard applied to the 14 main readers (which ARE all correctly named now — verified by grep).

### 7. LOW — `MongoDBModuleState.empty()` wording vs non-null acceptance

- remediation-design C2 (:336-341) specifies `STATE = MongoDBModuleState.empty()` as "all-null config + wereLoaded=false" while st-03 acceptance requires "`config()` never returns null before first publish". "All-null config" can be misread as `config == null` → NPE at ~81 migrated read sites (the exact r1 contracts finding-2 risk). The intent is clearly a non-null `MongoDBConfig` with null fields; state it explicitly in both places.

### 8. LOW — st-20's conditional lockout knobs absent from the ownership table

- st-20 (:518) may add auth-failure lockout knobs "via st-07-style wiring if approved". The ownership table (:75-91) claims every knob has exactly one owner but has no row for potential `INFRA_PLANE_AUTH_*`/lockout knobs. Add a row ("st-20 owns any knobs it introduces under D4") so the invariant survives the decision outcome.

## Verified resolved (r1 findings confirmed fixed — not re-litigated)

- **Compile-atomicity (r1 sizing #1, contracts #2):** st-03 is now purely additive (holder + `config()/state()/wereLoaded()/publish()`, fields untouched, "nothing calls config() yet", `clean verify` green, non-null default via `empty()`); st-04 does migrate-and-remove with `validate(candidate)` BEFORE publish and field removal at completion. Both compile-green at their own boundaries.
- **14 reader files (r1 sizing #2, contracts #1):** grep-verified — all 14 non-loader readers are named in st-04 touches (MongoStatusCommand, SavedEntitiesExecutor, 3 loaders, 4 repo impls, 4 services, MongoDBSetter) plus the EnvLoader itself; 12 coupled test files acknowledged (see finding 6 for count nit).
- **st-11 ordering (r1 sizing #2):** `depends_on: [st-04, st-05]` — correctly sequenced after both MongoDBSetter-sharing steps.
- **st-18 before st-17 (r1 sizing #3):** st-18 deps `[st-04]` only; st-17 deps include st-18 and st-23. Safe sub-fix no longer gated on D1/D2.
- **st-23 deps (r1 sizing #4):** `[st-01, st-02, st-04]` — includes st-02, excludes st-17; note documents the reversed serialization.
- **New steps all present:** st-30 TLS warning+stats, st-31 servlet pins, st-32 ValidateAction (st-24 deps include st-32 → tests certify fixed behavior), st-29 GridFS F6, st-34 env-presets (9 dirs verified on disk; compose `env_file` block confirmed), st-33 universal place/placeMany, widened coverage st-24/35/36.
- **Test-step gating (r1 sizing #5, completeness #5):** st-24 deps `[st-02, st-06, st-14, st-32]` — no blocked steps; st-35 deps all safe; **except** st-36 inherits the D6 stall via st-22 (finding 2).
- **st-26 coverage (r1 sizing #6):** depends_on now lists all 30+ impl steps incl. st-08/st-14/st-18/st-20/st-01/st-02 — the omitted-docs defect is fixed (residual semantics issue = finding 4).
- **D5/SDK contract (r1 ecosystem #1):** remediation-design S4 now correctly states the SDK DOES call `approve-access-to-end-point` with `Token-Owner`+`Id` headers and the server hashes `Id`; per-option wire-format analysis present; st-19 goal corrected ("SDK wire format IDENTICAL… SDK doesn't call CRUD — verified").
- **Stats ownership (r1 ecosystem #2, completeness #7):** ownership table gives every named knob exactly one owner; per-call keys (MANAGEMENT_WRITERS, SCAN_INDEX_POLICY/FIELDS, ADMIN_DATABASES) all stats-owned by st-07; residual gaps = findings 3, 8.
- **Contract fixes (r1 ecosystem #3, contracts #4-6):** A4 envelope is plain-final-class/NO-records (design :711, st-21 :191); `MongoBulkWriteException` named correctly with committed-prefix inference + no-committed-count caveat (design :419-433, st-09); st-11 acceptance now allows the two driver-forced `new String` conversions; P2 residency bound declared `O(maxSize + sweepInterval × addRate)` (design :578-584, st-06); A1 endpoint in st-22 touches includes `expl/downstream/rest-api.example.http` + st-26 docs.
- **Wave labeling (r1 sizing #9):** "Group A/B/C" replaces the misleading Wave-1 heading; PLAN §10 summary matches.
- **st-15 split (r1 sizing #8):** st-15a (seam+fakes) / st-15b (reload task) — sized correctly.
- **Env-presets (r1 completeness #6):** st-34 owns 18 files + README fix + `docker compose config --quiet` acceptance (command verified in verification section).
- **PLAN §10 wave summary** updated to match groups A/B/C.

## Open questions / unverified assumptions

- Whether the orchestrator intends blocked steps to be executable mid-wave when their decision lands early — the plan's semantics note implies yes, which makes finding 1's missing edges live risks rather than theoretical ones.
- st-20's "may split st-20a/b" and st-24/st-35/st-36 "split at execution if needed" escape hatches remain — acceptable per r1 precedent, but each split must update STATUS.md.
- Core `NetworkModule.SSL_ENABLED` accessor for st-30: r1 ecosystem critic already verified `ModuleManager.getNetworkModule()` + `SSL_ENABLED` field exist — st-30's "verify best location" hedge is now resolvable; no action needed.

## Required before approval

1. Add the missing `depends_on` edges in finding 1 (universal cluster + st-04↔st-05/st-10 + st-02↔st-08).
2. Resolve the st-22↔st-16 edge direction per finding 2 (recommended: st-16 depends on st-22).
3. Fix PLAN §9 knob list per finding 3.
4. Findings 4-8 are small text/count corrections — fold into the same revision.

A focused round-3 re-review of the dependency graph + PLAN §9/§5 text should suffice; no full re-audit needed.
