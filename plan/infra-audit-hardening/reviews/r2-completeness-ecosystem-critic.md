# Critique — completeness + ecosystem lens, ROUND 2 (focused re-review)

- **Lens:** COMPLETENESS vs user mandate + ECOSYSTEM correctness of r1 revisions.
- **Reviewed:** `plan/infra-audit-hardening/` @ 2026-12-22 — PLAN.md,
  `sections/{remediation-design,step-decomposition,verification-ops-publication}.md`
  (r1), `reviews/{completeness,ecosystem,contracts-verification,sizing}-critic-r1.md`,
  `research/*.md`, `STATUS.md`. Spot-verified against
  `sdks/infra-plane-integration-sdk` and `apps/infra-plane` working tree.
- **Verdict:** `CHANGES_REQUESTED` — the r1 completeness gaps are almost all
  closed, but the revision introduced one new dependency-graph defect and left
  two smaller unresolved inconsistencies.

## r1 finding disposition check (all verified closed unless noted)

| r1 finding | Disposition in r1 artifacts |
|---|---|
| S2 TLS warning had no step | **Closed** — st-30 (boot WARNING + `tlsEnabled` stats row, honest fallback if no core accessor; ecosystem r1 verified `ModuleManager.getNetworkModule()`/`NetworkModule.SSL_ENABLED` exist). |
| P6 servlet pins had no step | **Closed** — st-31 (`DEFAULT_PROPERTIES` pins, Boot 4.2 name verification, env-override doc path; correctly NOT a §7 knob — justified in ownership table). |
| S3.3 `ValidateAction` fix unassigned | **Closed** — st-32, ordered before st-24 (`st-24 depends_on` includes st-32). |
| Concurrency F6 (GridFS) dropped | **Closed** — st-29, explicit "fix now" disposition (C9), residual documented. |
| Widened test gap (5 controllers + 15 entity commands + L2DataLoadController + EndPointModule + models) | **Closed** — st-35 (5 CRUD services + Base + 4 entity repos) and st-36 (5 controllers, `commands/entities/{list,purge,reload}` wrappers, L2DataLoadController, L1CommandSetter, EndPointModule, InfraPlaneVersion, models) cover every row of surface-drift §4.2; QuickEntitiesAccess/ValidateAction in st-24. |
| env-presets `network.env`/`clients.env` unowned | **Closed** — st-34 (9×2 files + README "nine"→"eleven" + `docker compose config --quiet` acceptance). |
| §9 knob/stats inconsistency | **Partially closed** — step-decomposition knob-ownership table is correct and complete, but PLAN §9 text was NOT updated (Finding 3 below). |
| `expl/downstream/**` missing from st-26 | **Closed** — st-22 touches `expl/downstream/rest-api.example.http`; st-26 touches `expl/**`. |
| Universal `place`/`placeMany` find-then-insert unassigned | **Closed** — st-33 (perf F6 / concurrency F4 universal domain). |
| Core-engine listener threading + generic `query` endpoint open questions | **Closed** — both carried in step-decomposition "Open questions" + remediation-design; A2b explicitly REJECTED. |
| Ecosystem r1 F1: SDK token contract misstated | **Closed and verified accurate** — see spot-checks below. |
| Ecosystem r1 F2: per-call env knobs lacked stats rows | **Closed** — st-07 owns stats rows for all 4 per-call keys incl. pre-existing `ADMIN_DATABASES` gap. |
| Ecosystem r1 F3: A4 `record` contradiction | **Closed** — st-21/A4 specify plain final class, records banned. |

## SDK-contract spot-verification (st-19/D5 claims — all accurate)

- `AdditionlRequestsBuilder.approveAccessToEndPoint`
  (`sdks/infra-plane-integration-sdk/.../request_builders/AdditionlRequestsBuilder.java:29-60`):
  builds `GET {ROOT}/tokens/approve-access-to-end-point?endPoint=<encoded>`
  with headers `Token-Owner` + `Id` carrying the **clear** token id
  (comment line 52: "Id : clear token id"). Exactly as S4/st-19 claim.
- `InfraPlaneAdapter.approveAccessToEndPoint` (`InfraPlaneAdapter.java:652-689`)
  is the sole SDK caller; SDK `EndPointModule` exposes only
  `TOKENS_ROOT_ENDPOINT` + `TOKENS_APPROVE_ACCESS_TO_END_POINT_END_POINT`
  — **no SDK token-CRUD constants exist** (grep-verified). "SDK doesn't call
  CRUD" claim holds.
- Server side verified: `Tokens_Controller.java:33-97` CRUD endpoints take
  raw `id` **header** un-hashed; `:104-116` approve hashes `Id` via
  `AuthHashSupport.hashHeaderValue`. D5 option (a) "stop hashing `Id`,
  raw `_id`" leaves the SDK wire format byte-identical — claim accurate.

## Security coverage of every proposed endpoint — holds

st-22 `count-by-time-range` = READ-on-collection identical to
`fetch-docs-by-time-range` (+ denial test in acceptance); st-23 pagination =
additive optional params over the existing ownership filter; st-21 =
transport-envelope only; st-20 = extraction-only with service checks
retained; st-17 gates all 12 management writes fail-closed. No new API kind
lacks coverage.

## Concurrency mandate coverage — holds except Finding 4

F1→st-02, F2→st-03/04, F3→st-14, F4→st-08+st-33, F5→st-09, F6→st-29,
F7→st-06, F9→st-10, F10→st-05, F12→st-11, F13→st-01, F14→documented
residual (C3/S7), F15→C10 verified-safe. Nothing silently dropped except F8
(Finding 4).

---

## Findings (severity-ordered)

### 1. MEDIUM — New dependency-graph defect: st-29 / st-33 / st-22 / st-16 share `Universal_*` files with no `depends_on` edges

- **Plan location:** `step-decomposition.md` — st-29 (`depends_on: [st-09,
  st-13]`, touches `Universal_RepositoryImpl.java`, `Universal_Controller.java`,
  `Universal_Service.java`), st-33 (`depends_on: [st-09, st-12]`, touches
  `Universal_RepositoryImpl.java` + `Universal_Service.java`), st-22
  (`depends_on: [st-09, st-13, st-33, st-16]`, touches all three `Universal_*`
  files + `EndPointModule`), st-16 (`depends_on: [st-09, st-13]`, touches
  `Universal_RepositoryImpl.java`).
- **Evidence:** Group B is presented as parallel-safe once deps are met.
  st-22 correctly serializes behind st-33 (shared files) but **not** behind
  st-29, which edits the identical three files. st-33 and st-16 likewise share
  `Universal_RepositoryImpl.java` with no edge; st-29 vs st-33 share
  `Universal_RepositoryImpl.java` + `Universal_Service.java` with no edge.
  The plan's own `depends_on` semantics ("steps that genuinely share `touches`
  files must serialize") are violated among these four steps — two
  implementer subagents could be dispatched in parallel onto the same files.
  This defect was introduced by the r1 revision (st-29 and st-33 are new).
- **Required revision:** add the missing edges — minimum: st-33
  `depends_on` += st-29 (or vice versa, pick one canonical order, e.g.
  st-29 → st-33 → st-22 → st-16 or any consistent serialization of the four);
  st-16 must also serialize against st-29/st-33 on
  `Universal_RepositoryImpl.java`. Update the Group B wave summary
  accordingly.

### 2. MEDIUM — st-26 (and transitively st-27/st-28, st-36 via st-22) still hard-depend on BLOCKED steps; "landed steps" semantics not adopted

- **Plan location:** `step-decomposition.md` st-26 `depends_on` (line ~610)
  literally lists st-16, st-17, st-19, st-20 (all BLOCKED-pending-decision);
  st-36 `depends_on` includes st-22, which `depends_on` BLOCKED st-16.
- **Evidence:** r1 completeness finding #10 explicitly required rewording to
  "all landed impl steps" semantics — not done. Under the declared
  `depends_on` semantics ("may start only after ALL listed steps are DONE"),
  if the user rejects any of D1/D2/D5/D6/D4/D8, the corresponding BLOCKED step
  never reaches DONE and st-26 → st-27 → st-28 (publication) deadlock even
  though the landed work is complete and documentable. st-22's own
  status-note contemplates deferral ("resolve D6 or explicitly defer
  st-22") but no deferral semantics propagate to st-36/st-26.
- **Required revision:** change st-26 `depends_on` to "all non-blocked
  implementation steps" (or enumerate with an explicit "or-deferred"
  qualifier); same for st-36's dependency on st-22 (split the count-endpoint
  tests into a sub-item gated on st-22, or mark st-22 deferral as
  non-blocking for st-36). Record the deferral-propagation rule once in the
  `depends_on` semantics preamble.

### 3. LOW — PLAN §9 stats-output list still contradicts the revised knob ownership table

- **Plan location:** `PLAN.md:144-148` — "expected ~8: request caps,
  namespace-cache TTL/size, index policy, bulk ordering, **Mongo pool**,
  auth lockout, sweep interval, **servlet caps**, ADMIN_DATABASES stats".
- **Evidence:** the r1-revised `step-decomposition.md` ownership table
  correctly dispositions all three disputed items: Mongo pool knobs =
  **DEFERRED** (remediation-design P7), bulk ordering = code-only (st-09, "no
  knob"), `SERVER_TOMCAT_*` pins = constants, "NOT builder knobs"
  (remediation-design P6: "Stats surface: not applicable — justified
  deviation"). PLAN §9 was not updated and still advertises ~8 stats outputs
  including deferred/code-only/constants items — the exact inconsistency r1
  finding #7 targeted. Steps are authoritative so execution is unaffected,
  but PLAN.md is the top-level contract reviewers/implementers read first.
- **Required revision:** rewrite PLAN §9 to match the ownership table
  (~7 builder knobs + 4 per-call stats rows + `tlsEnabled` line + deferred
  Mongo pool recorded as follow-up).

### 4. LOW — Concurrency F8 (`Saved*` `reloadAll` wipe) has no explicit disposition

- **Plan location:** `research/concurrency-audit.md` F8 (LOW — "wipe is not
  atomic with concurrent cache use, **by design, benign**").
- **Evidence:** absent from remediation-design C10 "verified-safe" list,
  absent from the step-decomposition deferred-items list, absent from every
  step note — even though st-15b rewrites the reload path that performs the
  wipe. The audit itself rates it benign-by-design, so a one-line
  disposition ("accepted: reload is operator-initiated, bounded by
  `SAVED_ENTITIES_MAX_SIZE`, self-heals via read-through") suffices; silence
  is the only gap under the "ALL possible concurrency problems" mandate.
- **Required revision:** add F8 to C10 verified-safe or the deferred list
  with the benign-by-design rationale; optionally a code comment in
  st-15b's reload path.

### 5. LOW — st-02's conditional `ServiceReports_RepositoryImpl.java` touch can collide with st-08

- **Plan location:** st-02 `touches` lists
  `ServiceReports_RepositoryImpl.java (verify-only unless fetchById shares
  state)`; st-02 `depends_on: [st-01]` only, while st-08 (Group A) edits the
  same file.
- **Evidence:** if the st-02 implementer discovers `fetchById` shares cached
  state and must edit the repository, it races st-08's write-honesty changes
  to the same file with no serialization edge. Probability is low
  (audit indicates `fetchById` builds fresh from `Document`) but the plan's
  own shared-file rule argues for the edge.
- **Required revision:** either add st-08 to st-02 `depends_on`, or state in
  st-02 that the verify-only touch never produces a main-source edit
  (deviation → escalate to planner if it does).

## Open questions / unverified assumptions

- Whether `LxExecutionManagerInt` invokes listeners on multiple threads
  (core-side check) remains open and correctly gates only st-10/st-25
  sign-off — acceptable as recorded.
- Token `_id` storage convention remains genuinely unverifiable from the
  repo; D5's data-migration note covers it.
- I did not re-audit endpoint counts or re-verify every `path:line`
  citation; r1 verified-accurate claims were spot-checked where the
  revision touched them (SDK token contract, env-knob wiring, file lists).

## Required before approval

1. Add the missing `depends_on` edges among st-29/st-33/st-22/st-16 (F1).
2. Adopt "landed steps" semantics for st-26/st-36 vs BLOCKED steps, or add
   explicit deferral-propagation rules (F2).
3. Sync PLAN §9 stats list with the knob ownership table (F3).
4. Record an explicit F8 disposition (F4); optionally the st-02/st-08 edge (F5).

Findings 1–2 are plan-structure corrections only — no re-research needed; a
focused re-review of the edited `step-decomposition.md` + PLAN §9 should
suffice.
