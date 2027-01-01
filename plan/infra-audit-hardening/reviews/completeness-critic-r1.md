# Critique — completeness lens (r1)

- **Lens:** COMPLETENESS against the user mandate ("audit the infrastructure,
  find out what can be improved, and do it — API improvements allowed; every
  API must be covered by existing security or gain needed security tools for
  new API kinds; optimization; find and fix ALL possible concurrency problems").
- **Reviewed:** `plan/infra-audit-hardening/` @ 2026-12-22 — PLAN.md,
  `sections/{remediation-design,step-decomposition,verification-ops-publication}.md`,
  `research/{api-security,concurrency,performance,surface-drift}-audit.md`,
  STATUS.md.
- **Verdict:** `CHANGES_REQUESTED` (output-contract value: `CHANGES`)

The plan is strong: nearly every HIGH/MEDIUM finding maps to a concrete step
or an explicit D-ledger decision, the new-API security coverage claims hold
up under inspection, and verification/publication obligations are real. However,
several confirmed findings and surface obligations have **no owning step** —
they exist only as prose in `remediation-design.md`/PLAN §9 and would be
silently dropped at execution time. These are blocking for a completeness
lens because the mandate is "fix ALL" and the pipeline executes steps, not
prose.

---

## Findings (severity-ordered)

### 1. HIGH — S2 "safe now" TLS-warning fix has no implementation step

- **Plan location:** `remediation-design.md` S2 (lines ~146-152): boot-time
  `LogStatus.WARNING` when core `NetworkModule` reports TLS disabled + a
  `tlsEnabled=false` line in `*-stats` output + `security-model.md` doc note.
  Listed under "Safe fixes needing NO decision" is *not* claimed for this —
  it is presented as unconditional safe work.
- **Evidence:** `step-decomposition.md` has no step touching
  `SpringBootApplicationRunner`/`L2AppStarterImpl`/stats commands for TLS.
  The only trace is an orphaned assumption at
  `step-decomposition.md:500-501` ("core `NetworkModule` TLS flag accessor
  verified at implementation time for the S2 boot warning") — no step owns
  the verification or the warning. `st-20` is BLOCKED on D4/D8 and covers
  only the filter+lockout, not the TLS warning.
- **Required revision:** add a step (e.g. extend st-07/st-20 scope or a new
  st-0x) that implements the boot WARNING + stats `tlsEnabled` line +
  security-model doc bullet, with the `NetworkModule` accessor verification
  as an explicit task. If the planner intends to defer it, it must be an
  explicit documented deferral in the D-ledger, not silence.

### 2. HIGH — P6 servlet/server limits (perf F9) has no implementation step

- **Plan location:** `remediation-design.md` P6 (lines ~639-653) prescribes
  pinning `server.tomcat.threads.max`, `max-swallow-size`,
  `max-http-request-header-size` via
  `SpringBootApplicationRunner.DEFAULT_PROPERTIES`; performance-audit F9
  rates it MEDIUM. PLAN §9 even lists "servlet caps" among the ~8 expected
  `*-stats` outputs.
- **Evidence:** no step in `step-decomposition.md` touches
  `SpringBootApplicationRunner.java` for property pins. Wave summaries and
  `st-26` `depends_on` do not include it. Verification §2 (line ~73) frames
  it as a candidate env surface "document choice" but no step records the
  choice or lands the pins.
- **Required revision:** add a step (small — one file + property-name
  verification note for Boot 4.2) or an explicit D-ledger deferral with
  rationale. If env-exposed, it needs the full §7 knob wiring; if
  `DEFAULT_PROPERTIES`-only, state that and drop it from the §9 stats list.

### 3. HIGH — S3.3 `ValidateAction.serviceToServiceReport` fix has no implementation step

- **Plan location:** `remediation-design.md` S3.3 (lines ~184-187) and the
  "safe fixes needing NO decision" footer (line ~772) both commit to adding
  the `ownedServiceReports == null` guard + `LogStatus.SECURITY` denial log.
- **Evidence:** `step-decomposition.md` — `st-24` only adds *tests* for
  `ValidateAction` (`T/security/ValidateActionTest.java`); no step edits
  `security/ValidateAction.java`. st-01 touches only
  `ServiceReports_Service.java`. As written, st-24's acceptance ("every
  public method … ≥1 test per branch") would either fail against the
  current silent-false behavior or cement the defect.
- **Required revision:** assign the `ValidateAction` fix to an existing
  implementation step (st-01 is the natural home — same file family, same
  audit section) or a new step, and fix st-24's inputs accordingly.

### 4. MEDIUM-HIGH — Concurrency F6 (GridFS races + upload capacity) dropped without deferral

- **Plan location:** `research/concurrency-audit.md` F6 (lines ~167-172):
  fetch/delete-during-stream race, overwrite race, and 512 MiB uploads on
  servlet request threads (capacity hazard).
- **Evidence:** the remediation C-list (C1–C9) maps F1,F2,F3,F4,F5,F12,F7,
  F9-executor, and "verified-safe" — **F6 appears nowhere**: not fixed, not
  deferred, not in the D-ledger, not in C9's verified-safe list. The mandate
  says "find and fix ALL possible concurrency problems"; a theoretical/low
  finding still requires an explicit disposition. (F8 reloadAll-wipe is
  arguably covered by "by design, benign" in research, but F6 is not.)
- **Required revision:** add an explicit disposition — either a fix step
  (e.g. document the residual + bound via P6 thread caps), a documented
  deferral entry in remediation-design §C-list or D-ledger, or move it into
  C9 verified-safe with justification.

### 5. MEDIUM-HIGH — st-24 test step is narrower than the audited gap; controllers/command wrappers/misc dropped

- **Plan location:** `step-decomposition.md` st-24 vs
  `research/surface-drift-audit.md` §4.2 and
  `verification-ops-publication.md` §3.3 (which prescribes **five** test
  groupings).
- **Evidence:** §4.2's confirmed gaps include the 5 untested controllers
  (`Base`, `Configs`, `Services`, `Tokens`, `ServiceReports`), the 15
  `commands/entities/{list,purge,reload}/*Command` wrappers, and misc
  (`L1CommandSetter`, `L2DataLoadController`, `EndPointModule`, models).
  st-24's goal/touches cover only SecurityController methods, ValidateAction,
  the four CRUD services, the four CRUD repos, and QuickEntitiesAccess.
  Controller tests and command-wrapper smoke tests — explicitly prescribed
  in verification §3.3 items 4–5 — have no step and no deferral.
- **Required revision:** either extend st-24 (or add st-24b/c as the step
  itself anticipates) to cover controller + command-wrapper tests, or record
  an explicit scope deferral in PLAN §2/D-ledger. The step's own note
  ("split per-domain … at execution") does not excuse omitting whole
  categories from the plan.

### 6. MEDIUM — `docker/env-presets` `network.env`+`clients.env` fix has no owning step

- **Plan location:** PLAN §8/§13 and verification §3.2 prescribe adding 18
  new files (or documenting intentional omission) — an open user decision.
- **Evidence:** `st-26` `touches` lists only
  `docker/env-presets/*/infra-plane.env` — the glob cannot match
  `network.env`/`clients.env`, and no step owns creating them or updating
  `docker/env-presets/README.md` "nine"→"eleven". The decision is logged
  but unassigned; st-26's `depends_on` doesn't gate on it either.
- **Required revision:** add the env-presets remediation to st-26's
  `touches`/`outputs` (or a dedicated step) once the open question is
  answered, including the README count fix and `docker compose config
  --quiet` acceptance (currently absent from st-26 acceptance).

### 7. MEDIUM — PLAN §9 knob/stats list is inconsistent with the actual steps

- **Plan location:** PLAN §9 ("expected ~8": request caps, namespace-cache
  TTL/size, index policy, bulk ordering, **Mongo pool**, auth lockout, sweep
  interval, servlet caps, **ADMIN_DATABASES stats**).
- **Evidence:**
  - *Mongo pool:* perf F7/P7 explicitly **defers** pool knobs ("not in
    scope unless user asks") — yet §9 lists them and verification §2 lists
    candidate `MONGO_DB_POOL_*` vars. Contradiction; also no D-ledger item.
  - *Servlet caps:* see finding 2 — no step.
  - *Bulk ordering:* C5/D10 recommends `ordered(true)`+counts as a
    code-only fix; verification §2 hedges "may be code-only". §9 implies a
    knob/stats row that st-09 does not produce (st-07 adds exactly 7 perf
    knobs; st-09 adds none).
  - *ADMIN_DATABASES stats:* surface-drift §3.4/impl-note #4 flags the
    missing stats surface; PLAN §9 lists it, but no step assigns it —
    st-07's stats output is fixed at "12 values (5 existing + 7 new)".
- **Required revision:** reconcile §9 with step outputs — either add the
  missing wiring to st-07/st-09/st-20 or correct §9 to describe only what
  steps deliver, and add an explicit deferral/decision for pool knobs.

### 8. MEDIUM — Contract-sync surface for the new endpoint is incompletely wired into st-26

- **Plan location:** verification §4 table requires `expl/downstream/
  rest-api.example.http` updates for new endpoints; st-22 adds
  `count-by-time-range`.
- **Evidence:** st-26 `touches` includes `expl/environment/**` but **not**
  `expl/downstream/rest-api.example.http` or `expl/downstream/
  integration-expectations.md`. `endpoints.md` 47→48 recount is covered by
  st-26's `docs/**`, but the .http example — a named sync surface — is not.
- **Required revision:** add `expl/downstream/**` to st-26 touches/outputs.

### 9. MEDIUM — Perf F6 (universal `place()` find-then-insert) unassigned

- **Plan location:** performance-audit F6 (line ~196) and concurrency F4
  both note `Universal_RepositoryImpl.place`'s `find().first()` +
  `insertOne` (2 RTTs, TOCTOU benign via dup-key).
- **Evidence:** C4/st-08 scopes the honest-write fix to the **four entity
  repositories only**; st-13 touches `Universal_RepositoryImpl` but only
  for `_id` validation/no-match honesty on remove/replace — the
  find-pre-check removal in `place`/`placeMany` is not listed in any
  step's outputs.
- **Required revision:** extend st-08 or st-13 outputs to cover the
  universal `place`/`placeMany` pre-check removal (or document why it is
  kept — e.g. friendlier error message — as an explicit decision).

### 10. LOW — Carried-over open questions and minor inconsistencies

- `research/concurrency-audit.md` §5 recommends a **core-side check** of
  `LxExecutionManagerInt` listener-callback threading (affects F9's
  misattribution window). The plan's open-questions section does not carry
  this; st-10 fixes the blunt `clear()` but the engine-side assumption is
  unverified. Add to open questions or st-25 inputs.
- `research/api-security-audit.md` §4.3 lists a **generic `query`
  endpoint** opportunity; it is neither proposed nor explicitly rejected
  (A2 count-by-id-set *is* explicitly rejected — the query endpoint should
  get the same treatment for completeness).
- PLAN §10 wave summary says Wave 1 = "st-01…st-11" but
  `step-decomposition.md` correctly places st-02/04/05/06/11 in Wave 2 —
  fix the summary to match the authoritative decomposition.
- st-26 `depends_on` includes BLOCKED steps st-16/17/19; if the user
  declines those decisions, st-26 must still run for landed work —
  reword to "all landed impl steps" semantics.
- st-24 `depends_on` includes st-19 (BLOCKED on D5); same caveat — token
  tests may need to land against the unresolved convention or be split.

---

## What checks out (for the record)

- **New-API security coverage holds:** A1 (`count-by-time-range`) reuses
  the READ-on-collection check identical to `fetch-docs-by-time-range` and
  depends on st-13's validation; A3 pagination keeps the existing
  ownership filter (additive params, post-filter semantics documented);
  A4 is transport-envelope only with service-layer auth untouched; A6 is
  extraction-only with service checks retained. st-22's acceptance
  explicitly requires the denial-path test. No new API kind lacks coverage.
- **Concurrency coverage is otherwise complete:** confirmed F1–F5, F7,
  F9, F12, F13, F14 all map to st-01/02/03/04/08/09/10/11/14/24 with tests;
  theoretical items F8/F11/F15 and the `InfraPlanePerformanceModule`
  check-then-act nit are either benign-by-design or arguably need the same
  explicit-disposition treatment as F6 (fold into finding 4's revision).
- **§5/§9/§11 obligations:** st-26 (docs, Last-verified, env-var surfaces,
  CHANGELOG, stale comment) + st-27 (§11 audit artifact) + st-28 gated
  publication satisfy the protocol; verification commands are real and
  repo-derived.

## Required revisions before re-review

1. Add/assign steps (or explicit D-ledger deferrals) for: S2 TLS warning +
   stats line (F1), P6 servlet pins (F2), S3.3 `ValidateAction` fix (F3),
   concurrency F6 disposition (F4), st-24 scope vs §4.2 gaps (F5),
   env-presets `network.env`/`clients.env` (F6), §9-vs-steps knob
   reconciliation incl. ADMIN_DATABASES stats and pool-knob deferral (F7),
   `expl/downstream/**` in st-26 (F8), universal `place` pre-check (F9).
2. Carry the core-engine listener-threading open question and the generic
   `query` endpoint reject/accept decision into the plan (F10).
3. Fix PLAN §10 wave summary; clarify st-26/st-24 `depends_on` semantics
   for BLOCKED steps.

## Open questions / unverified assumptions

- Whether the planner considers findings 1–3 "safe fixes" implicitly
  covered by wave scope — they are not; steps are the unit of execution.
- D5's unresolved token `_id` convention may force st-24 token-test
  expectations to be written twice; acceptable but worth noting at
  approval.
