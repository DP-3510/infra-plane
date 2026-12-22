# Critic verdict — sizing + dependency correctness

- Lens: STEP SIZING + DEPENDENCY CORRECTNESS
- Plan reviewed: `plan/infra-audit-hardening/` as of 2026-12-22 (PLAN.md STATUS: IN_REVIEW; step-decomposition.md st-01…st-28; remediation-design.md)
- Verdict: **CHANGES** (CHANGES_REQUESTED)

Evidence verified against the working tree on `main-dev`
(`infra-plane/src/main/java/io/github/dp3510/infra_plane/`).

## Findings (ordered by severity)

### 1. MAJOR — st-03 cannot satisfy its own acceptance; st-03/st-04 split produces a non-compiling intermediate state

- Location: step-decomposition.md st-03 (lines ~94-107), st-04 (~109-121); remediation-design.md C2 item 5.
- Evidence: `modules/MongoDBModule.java:8-25` exposes ~10 `public static` fields read by 15 files (grep-verified list below). st-03's goal is to "replace scattered `public static` non-volatile fields with a single `volatile MongoDBConfig`" — i.e. remove the fields — while its acceptance requires `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` green. That is impossible until every reader is migrated (st-04's entire scope). The plan half-acknowledges this in st-03's acceptance note ("if compile breaks between steps, merge st-03+st-04 … decide at impl"), but remediation-design.md C2 explicitly forbids the only alternative that would compile ("do NOT keep [deprecated volatile field mirrors]"). An acceptance criterion that is non-deterministic and decided at implementation time is not an acceptance criterion.
- Correction required: restructure the split so each step compiles. Recommended: (a) st-03a — add `MongoDBConfig` + `MongoDBModule.config()`/`publish()` and have the env loader populate BOTH the legacy fields and the holder (additive, compiles, testable); (b) st-03b — migrate all call sites to `config()`, then remove the legacy fields and simplify the loader to assemble-then-publish. Alternatively merge st-03+st-04 into one step and record the size deviation explicitly. Either way, remove the "decide at impl / maybe merge" hedge from acceptance.

### 2. MAJOR — st-04 `touches` is incomplete; three loader files reading `MongoDBModule.*` are missing, creating a hidden overlap with st-11

- Location: st-04 touches (line ~115): `M/services/*.java (6 files)`, `M/repositories/implementations/*.java (5 files)`, `M/setters/MongoDBSetter.java`, `M/commands/status/MongoStatusCommand.java`, `M/execution/SavedEntitiesExecutor.java`, `M/security/* (if referenced)`.
- Evidence: `grep -rln "MongoDBModule\.\(MONGO_DB_USE\|…\)"` over `src/main` returns 15 files. st-04's list omits `loaders/env/AdditionalVaultSecrets_EnvLoader.java`, `loaders/env/MongoDBSecrets_EnvLoader.java`, and `loaders/remote/AdditionalSecrets_Loader.java` — all of which read `MongoDBModule` fields and will fail compilation the moment st-03 removes them. Two of these (`AdditionalSecrets_Loader.java`, `AdditionalVaultSecrets_EnvLoader.java`) are also in **st-11's** touches, and st-11 depends only on `[st-05]` — not on st-04. st-11 and st-04 can therefore run concurrently and edit the same files → merge conflict / lost work. Also note st-04 claims "6 services" and "5 repository impls"; actual field readers are 4 services (Configs, ServiceReports, Services, Tokens — `Universal_Service.java` has zero `MongoDBModule.` references, verified) and 4 entity repo impls (Universal_RepositoryImpl is not a reader).
- Correction required: add the three loader files to st-04 touches (and fix the file counts); add `st-04` to st-11's `depends_on` (or explicitly sequence st-11 after st-04) since they share `AdditionalSecrets_Loader.java` + `AdditionalVaultSecrets_EnvLoader.java` + `MongoDBSetter.java` test files.

### 3. MAJOR — st-18 (explicitly "safe sub-fix … ship regardless") is gated behind BLOCKED st-17

- Location: st-18 depends_on `[st-17, st-04]` (line ~327); remediation-design.md S1 "Safe sub-fixes that do NOT need the decision (ship regardless)".
- Evidence: the `authHashKey` strip is designated decision-independent, yet st-17 is BLOCKED pending user decisions D1/D2. If the user defers D1/D2, a safe, already-designed fix stalls indefinitely. The real reason for the dependency is file overlap (`Services_Service.java` touched by both st-17 and st-18), not a semantic need.
- Correction required: reorder — let st-18 depend only on `[st-04]` and run before st-17 (st-17 already depends on st-14→st-08→…; add `st-18` to st-17's depends_on instead, or accept sequential file ordering via the wave gate). Same reasoning applies to st-23's transitive stall through st-17 (see finding 5).

### 4. MEDIUM — st-23 missing `depends_on: st-02`; both edit `ServiceReports_Service.java`

- Location: st-23 touches `M/services/{Configs,ServiceReports}_Service.java` (line ~402), depends_on `[st-01, st-17, st-04]`.
- Evidence: st-02 also touches `M/services/ServiceReports_Service.java` (replaceContentOfOwnedById region, lines ~158-177) and nothing in st-23's dependency chain reaches st-02 (st-17→st-14→st-08→[]; st-04→st-03). st-02 and st-23 can run in the same wave and edit the same file.
- Correction required: add `st-02` to st-23's depends_on (cheap, st-02 is early-wave anyway).

### 5. MEDIUM — st-23 and st-24 are transitively blocked by decisions they don't need

- Location: st-23 depends_on includes `st-17` (BLOCKED on D1/D2); st-24 depends_on `[st-02, st-08, st-14, st-17, st-18, st-19]` — three of which are BLOCKED (st-17, st-19) or decision-adjacent (st-18 per finding 3).
- Evidence: pagination over owned lists (st-23) and most of the legacy-CRUD/SecurityController test matrix (st-24) do not semantically require the management-writers allowlist or token `_id` convention. As written, Wave 3 test/docs work cannot start until ALL of D1/D2/D5 resolve — an unnecessary serialization that also delays st-26/st-27/st-28.
- Correction required: either (a) split st-24 per its own note into st-24a (security methods — genuinely needs st-17) / st-24b/c (services+repos — needs only st-08/st-14/st-02) so unblocked domains proceed, or (b) document explicitly that Wave 3 is decision-gated as a whole and adjust PLAN.md §10 wording accordingly. For st-23, if the st-17 dep is purely file-ordering on `Configs_Service`/`ServiceReports_Service`, state that and provide an ordering mechanism that doesn't require D1/D2 (e.g. run st-23 before st-17 once st-18 reorder from finding 3 lands).

### 6. MEDIUM — st-26 `depends_on` omits steps whose landed behavior it must document

- Location: st-26 depends_on `[st-05, st-06, st-07, st-12, st-16, st-17, st-19, st-21, st-22, st-23]` (line ~446).
- Evidence: remediation-design.md S7 explicitly requires documenting the `Saved*` evict-before-write ordering/staleness contract — that is **st-14** (and st-08's honest LogStatus changes), neither of which is in the list. st-18's `authHashKey` strip changes the service response shape → `docs/service/security-model.md` must describe it; st-20 (if D4/D8 = implement) adds lockout env knobs that per protocol §7 require argument pages + expl + preset entries + stats output — all produced by st-26. st-01/st-02 change observable endpoint behavior (always-error → success; WARNING→SECURITY) that endpoint docs may describe. Docs written before these land = the exact "planned-but-unlanded / stale" defect class the docs gate exists to prevent.
- Correction required: add `st-08, st-14, st-18, st-20` (and consider `st-01, st-02`) to st-26's depends_on, or state a rule that st-26 re-runs its verification pass after every late-landing impl step.

### 7. MEDIUM — st-16 and st-22 both edit `Universal_RepositoryImpl.java` with no ordering dependency

- Location: st-16 touches `M/repositories/implementations/Universal_RepositoryImpl.java` (line ~296); st-22 touches the same file (line ~387). st-16 depends_on `[st-09, st-13]`; st-22 depends_on `[st-09, st-13]` — identical, no edge between them.
- Evidence: st-16 is BLOCKED on D6 but the plan notes blocked steps "may land earlier if decisions arrive". If D6 resolves while st-22 is in flight (or vice versa), two agents edit the same repository impl concurrently.
- Correction required: add an ordering edge — simplest is `st-22 depends_on st-16` with a note that if D6 is unresolved at st-22 execution, st-22 proceeds and st-16 rebases on it (or vice versa); pick one direction and record it.

### 8. LOW — st-15 is borderline-oversized for one session

- Location: st-15 (lines ~275-288). Scope: add `fetchByIds` to 4 entity `*RepositoryInt` seams + 4 impls + all in-memory fakes (`T/execution/Fake*Repository.java`) + chunked reload task rewrite (`SavedEntitiesReloadTask`/`Workload`/`StoreAdapter`/`StoreInt`). That is two concerns (repository seam vs. executor reload path) across ~10+ files.
- Correction required: either accept with an explicit size note like st-17/st-24 carry, or pre-split into st-15a (seam+impls+fakes) / st-15b (reload task chunking). Not blocking if the implementer is allowed the same "record deviation" escape hatch.

### 9. LOW — "## Wave 1 — independent fixes" heading contradicts the actual dependency graph

- Location: step-decomposition.md line ~61 vs. the per-step depends_on fields and the "Dependency summary" (lines ~488-492).
- Evidence: the section labelled Wave 1 contains st-02 (dep st-01), st-04 (dep st-03), st-05/st-06 (dep st-07), st-11 (dep st-05) — none independent. The bottom summary correctly places them in later waves, so this is a labeling defect, not a scheduling defect — but a fresh-context implementer reading top-down could start st-05 before st-07 lands.
- Correction required: rename the heading (e.g. "## Implementation steps (waves per dependency summary)") or move st-02/st-04/st-05/st-06/st-11 under the Wave 2 heading.

## What checks out

- Schema completeness: all 28 steps carry id/stage/title/goal/depends_on/touches/inputs/outputs/acceptance/size; BLOCKED steps (st-16, st-17, st-19, st-20) carry explicit `status-note`s and decision references (D1/D2/D4/D5/D6/D8) consistent with PLAN.md §13 and remediation-design.md.
- Wave-1 parallel set {st-01, st-03, st-07, st-08, st-09, st-10} is genuinely disjoint on `touches` (verified: ServiceReports_Service / MongoDBModule+loader / performance builder+module+stats / 4 entity repo impls / Universal_RepositoryImpl / SavedEntitiesExecutor — no shared files).
- Cross-step artifact handoffs are correctly wired: st-07 knobs → st-05/st-06 consumers (depends_on declared); st-06 `addBatch` → st-15 (declared); st-08 honest writes → st-14 ordering → st-15 batch refetch chain is consistent.
- Acceptance commands are the discovered repo commands (`mvn -f ./infra-plane/pom.xml …`, `-Pjcstress`, `tools/docs/check-docs.sh`), matching pom.xml/ci.yml as claimed; st-07's "12 values (5 existing + 7 new)" matches `InfraPlanePerformanceStatsCommand.java:30-35` (5 parsed knobs today) and the builder's 5 parse sites.
- st-24 and st-17 already carry honest "split if needed / borderline" size notes — good practice.

## Open questions / unverified assumptions

- Whether st-04's "M/security/* (if referenced)" hides real readers — grep found none today, but the hedge should be resolved to a definite list during revision.
- Whether `MongoDBSecrets_EnvLoader` / `AdditionalVaultSecrets_EnvLoader` read fields or only write them; either way they break on field removal and belong in st-04.
- PLAN.md §10 says "28 steps … 3 waves"; after the recommended st-03 split/reorder the count becomes 29 — update PLAN.md §10 and STATUS.md consistently.

## Required before approval

1. Resolve finding 1 (st-03/st-04 compile-atomicity) — restructure or merge; remove impl-time hedging from acceptance.
2. Fix finding 2 (st-04 touches + st-11 dependency).
3. Fix finding 3 (st-18 ordering vs BLOCKED st-17).
4. Fix findings 4-7 (missing/extra depends_on edges: st-23←st-02, st-26←{st-08,st-14,st-18,st-20,…}, st-22↔st-16, st-24 gating strategy).
5. Findings 8-9 are recommended cleanups; may be deferred with recorded deviations.

Another critique round is required after planner revision (re-review of the dependency graph and touches matrix at minimum).
