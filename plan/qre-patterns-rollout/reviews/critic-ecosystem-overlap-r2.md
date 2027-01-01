# CRITIC VERDICT (r2) — ecosystem overlap + cross-initiative airspace

- Lens: ecosystem correctness, plan completeness vs research applicability map, overlap-resolution
  matrix accuracy vs `plan/core-alignment/`, wire-compat soundness, open-question triage.
- Plan reviewed: `plan/qre-patterns-rollout/` revised after r1 (PLAN.md STATUS: IN_REVIEW +
  sections/01–06), re-checked against `plan/core-alignment/` and live code evidence cited in
  `reviews/critic-ecosystem-overlap.md` (r1).
- Verdict: **APPROVE**

## Prior-finding resolution status

### F1 (HIGH) — write-semantics — RESOLVED

- `sections/02-bounded-remote-operations.md` §2 (:37-41) now states "Behavior preservation is
  the rule": per-chunk ops keep the exact driver calls — `bulkWrite` with
  `BulkWriteOptions().ordered(false)`, `deleteMany`, `find(in(...))`; "no `insertMany`, no
  ordering guarantees introduced".
- §3.2 merge table (:101-105) specs per-chunk `bulkWrite(models, ordered(false))` for
  `placeMany`/`replaceManyById`, `deleteMany` for `removeManyById`, `find(in)` for the two
  fetch ops; `replaceManyById` upfront `_id` validation correctly kept outside the chunk loop
  (:104 — prevents chunk-1 commit before a later chunk's validation failure).
- The one genuine residual (chunk-boundary partial-failure surface) is recorded honestly as
  **OQ-8** — PLAN.md §13 (:386-391, listed under "Genuine user questions"), `sections/01` §4
  (:62, OPEN row), `sections/02` §3.2 (:107-112). Not silently absorbed — correct treatment.
- PLAN.md §2 (:24-28) and §7 (:148-151) wording updated: "per-chunk fail-fast matches existing
  whole-op failure semantics", "same ordering class as today, per OQ-2 decision". The
  "wire-compatible" claim no longer overclaims.

### F2 (MEDIUM) — q08 docs layout — RESOLVED

- q08 touches now `docs/1.5.1/arguments/infra-plane/INFRA_PLANE_*.md` (three pages) **plus**
  `docs/1.5.1/arguments/README.md` index rows (PLAN.md :303, :305, :308); acceptance requires
  format match with sibling `MONGO_DB_*` pages from core-alignment s05-02b (:307) and cites
  the governing section (`sections/05-docs-examples-deployment.md §1.3 :102,:501-507`, :304).
- PLAN.md §5 tree (:122-123) mirrors the subdirectory layout. Consistent everywhere.

### F3 (MEDIUM) — op count / citations — RESOLVED (one cosmetic residue, see N1)

- Exactly **5** ops stated consistently: PLAN.md §2 (:22-28), §3 (:64-68 with `fetchAll`(:145)
  explicitly labeled "explicit non-goal pending OQ-1"), sections/01 §2 (:30), sections/02 §1
  (:6-19, "one line-ref convention used across all plan docs"), §6 (:164 "exactly 5 call
  sites"). q04 acceptance requires `chunkRanges` at exactly 5 call sites (PLAN.md :245).
- `fetchAll` is evidence-of-problem only, never q04 scope — sections/02 §5 (:155-160).

### F4 (LOW) — unchecked `getData()` in new helper call sites — RESOLVED

- `sections/02` §3.1 (:69-84) specs the explicit two-line `getSuccess()` check with an
  index-loop (enhanced-for correctly avoided); §3.2 step 3 (:94) wires it; acceptance greps
  for it (:167). PLAN.md §7 env contract and q04 acceptance (:247) reinforce.

### F5 (LOW) — unrecorded file-overlap edges — RESOLVED

- `sections/01` §2 gained both rows: pom.xml overlap q01/q07 vs core-alignment s02-pom/s06-02
  (:34, "RECORDED — resolvable under OQ-7 ruling") and Saved*.java overlap q05 vs s04-02
  (:35, "RECORDED — low risk, no gate", with the s04-02 touches cite
  `sections/04-output-tools-and-commands.md:316` and on-disk helper evidence
  `SavedServices.java:52,56`). §3 sequencing rules (:42-44) now correctly scope gates to
  genuinely overlapping files.

### F6 (LOW) — citation drift — RESOLVED

- `Services_Service.java:19` (field) + ctor :25-29 now cited in sections/01 (:23, :27) and
  PLAN.md §3 (:79). The inverted git range is gone — sections/01 :10 and sections/06 :5 now
  list real commits (`dd9109f`, `bd91f23`, `35df687`, `437a6d9`).

## New-issue check on the revision

- **OQ-8 surfacing — SOUND.** It is a genuine user decision: listed under "Genuine user
  questions at the approval gate" (PLAN.md §13 :386-391), OPEN in the non-adoptions table
  (sections/01 §4 :62), and explained with its actual mechanics in sections/02 §3.2. The
  framing is honest — "inherent to any chunking strategy; no compensating design preserves
  single-round-trip semantics" — and correctly requires sign-off rather than silent acceptance.
- **OQ-2 resolution — SOUND.** Driver-order `$in` has no ordering contract to preserve;
  "document, don't ask" matches my r1 recommendation. Recorded as DECIDED in PLAN.md §13
  (:362-365) and sections/01 §4 (:61).
- **OQ-5 resolution — SOUND.** Negative caching stays OUT as a recorded non-adoption with
  security rationale (sections/01 §4 :59, sections/04 §3 :74-79); correctly moved from open
  question to decided non-goal.
- **No new scope creep introduced.** q07's gate-waiver escalation note (PLAN.md :293) and the
  `.gitignore plan/` publication precondition (:350-355) are tightening, not expansion.
  Matrix remains accurate; no core-alignment item double-planned; all DEFER/ABSORB/OWNED
  rows verified against the same evidence as r1.

## Non-blocking observations (no re-review round required)

- **N1 (LOW, cosmetic):** `sections/03-performance-config-module.md` §3 knob table (:79)
  reads "chunk size for the 5 many-ops + `checkExistanceManyById`" — the pre-fix phrasing that
  implies 6 ops; `checkExistanceManyById` is one of the 5. The authoritative specs (sections/02
  §1 table, acceptance "exactly 5 call sites") are unambiguous, so this cannot mislead
  implementation, but the planner should correct the cell to "the 5 caller-sized ops (incl.
  `checkExistanceManyById`)" on the next touch of the file.
- **N2 (status hygiene, not plan content):** `STATUS.md` contains two `## Critique log`
  headers (:49 and :73) — the r1 deviation log and the r1 critique log landed under separate
  same-named sections. Orchestrator may merge them when appending this round's entry; no plan
  impact.

## Verdict rationale

APPROVE — all six r1 findings are verifiably resolved with correct, evidence-backed plan
text; the newly added OQ-8 is properly surfaced as a user decision at the approval gate;
OQ-2/OQ-5 resolutions are sound; and the revision introduced no new defects beyond one
cosmetic wording residue (N1) that does not affect any acceptance criterion or design
decision. No further critique round is required from this lens; the plan is ready for the
user approval gate with OQ-1, OQ-3, OQ-4, OQ-6, OQ-7, OQ-8 as the open user questions.
