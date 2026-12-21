# Critic verdict — amendment 2026-12-18, round 2 (completeness + sizing propagation)

- Lens: verify every r1 finding (completeness critic-amendment-r1-completeness.md + sizing critic-amendment-r1-sizing.md) is resolved; check revision blocks for new defects.
- Reviewed: revision blocks appended to `sections/03-core-resync-features-license.md` (lines 116–199), `sections/04-docs-parity.md` (lines 136–191), `sections/05-expl-docker-ci.md` (lines 76–109); `STATUS.md` "Amendment step table (2026-12-18, post-critic-r1 revision)" (lines ~159–198); `PLAN.md` §"Amendment 2026-12-18" wave table (lines 165–176).
- Verdict: **CHANGES_REQUESTED** — all r1 findings are resolved in the section revisions and STATUS.md, but the corrections were NOT propagated to the PLAN.md wave table, which still states the pre-revision (rejected) schedule and directly contradicts three section-level decisions.

## r1 finding disposition (all verified)

### Completeness r1

- **B1 (core rebuild) — RESOLVED.** New step `core-01` added (sections/03:118–129): build+install core `dev`@`646502d`, jar sha256 recorded, acceptance via `dependency:tree` + `LxSecretStoreInt.class` presence. Verified: `LxSecretStoreInt.java` exists at `core/interfaces/environment/`; core `dev`=646502d812da…, `main`=e9de3c8 (tree-equal claim plausible). STATUS table row `core-01 | N0` present.
- **B2 (feat-01 mis-scope) — RESOLVED.** Rescoped (sections/03:145–154): `setClient()` fallback chain → `ModuleManager.getPreferredHttpClient()`; verified `getPreferredHttpClient()` exists at `core/core/ModuleManager.java:467` and `AdditionalSecrets_Loader.java:21,103` still hand-rolls `setClient()`. Zero raw `HttpClient.send` confirmed by grep (only the loader file references `HttpClient`).
- **M1 (STATUS stale) — RESOLVED.** STATUS.md gained "Amendment step table" with all new/split ids, wave assignments, and a "Superseded by amendment" line covering doc-04a/04b/05, expl-01, docker-01.
- **M2 (arguments/core env-var gap) — RESOLVED.** lic-01 item 6 reassigned to doc-02/03 re-review (sections/03:193–197); STATUS doc-02/03 row notes re-review must update the page vs @646502d env vars (`ROOT_PROTECTION_*`, `HTTP_REQUESTS_RETRY_*`, fallback/body-reader families named).
- **Minors — RESOLVED.** registry-store/`WorkloadPerformanceProfile` evaluate-and-document added to feat-02 (sections/03:170–174) and feat-03 (176–179); OWASP tightened to Trivy-only with documented rationale (sections/04:186–191, matches STATUS orchestrator note "no security-scan profile"); expl/docker env alignment made unconditional (sections/05:91–95).

### Sizing r1

- **F1 — RESOLVED.** feat-02 split into 02a spike / 02b remaining Saved* workloads / 02c universal batch with per-op justification (sections/03:156–169); STATUS rows feat-02a/b/c.
- **F2 — RESOLVED.** docs-08→a/b/c, docs-09→a/b, docs-10→a/b with concrete page inventories (sections/04:145–174); STATUS rows updated.
- **F3 — RESOLVED (with nit, see N2 below).** verify-02 override in sections/05:78–89 lists all five amendment gates incl. `check-docs.sh` and `docker compose ... config`.
- **F4 — RESOLVED.** Fat-JAR claim removed; acceptance now `diff -q` vs `core/LICENSE` + pom `<licenses>` + GPL grep (sections/03:187–192).
- **F5 — RESOLVED in section 04** (tools-01 immediately after docs-06, explicit N4 order at sections/04:140–143) — **but see B-R2-1: PLAN.md still contradicts this.**
- **F6 — RESOLVED.** rb-16 split into rb-16a (mechanical sweep) / rb-16b (semantic audit + green gate); core-01 records provenance (sections/03:118–143).
- **F7 — RESOLVED.** jcstress smoke flags pinned: `-Djcstress.iters=1 -Djcstress.time=50` (sections/03:181–185).
- **F8 — RESOLVED.** All-doc-steps acceptance now requires Last-verified footer + ≥5-claim reviewer spot-check + `check-docs.sh` green; docs-11 env vars cross-checked against `Parse.toX` sites AND core docs; ci-01 gets concrete `yaml.safe_load` check (sections/04:176–191).
- **F9 — RESOLVED in section 03** (lic-01 lands N3 AFTER feat-05, sections/03:198–199) — **but see B-R2-1: PLAN.md still says "any time after rb-16".**

## Blocking finding

### B-R2-1. PLAN.md wave table was not propagated — it still schedules the rejected pre-revision plan and contradicts the section revisions

- Location: `PLAN.md:165–176` ("### New waves" under §"Amendment 2026-12-18").
- Evidence — three direct contradictions between PLAN.md and the approved revision blocks:
  1. `PLAN.md:168` `N1 | rb-16` and `:169` `feat-02` — unsplit. Sections now define `core-01` (N0), `rb-16a`/`rb-16b`, `feat-02a`/`02b`/`02c`, `docs-08a/b/c`, `docs-09a/b`, `docs-10a/b`. PLAN.md has no N0 row at all.
  2. `PLAN.md:171` N4 ends `→ tools-01` — the exact ordering F5 rejected (docs-10's check-links acceptance cannot pass before tools-01 exists). Section 04 revision (lines 140–143) correctly orders `… → docs-06 → tools-01 → docs-07 → …`.
  3. `PLAN.md:170` N3 `lic-01 … can land any time after rb-16` — contradicts sections/03:198–199 (lic-01 AFTER feat-05 to avoid the pom `<licenses>` vs jcstress-profile conflict) and the F9 correction.
- Why blocking: PLAN.md is the document the user approves and the orchestrator schedules from; a resumed agent reading only PLAN.md re-creates the F5 ordering defect and the lic-01 pom race. This is the same propagation-gap class treated as blocking in earlier rounds.
- Required correction: rewrite the "### New waves" table to mirror STATUS.md's amendment table — add N0/core-01, split ids, corrected N4 order (tools-01 after docs-06), N3 lic-01 "after feat-05", N5/N6 unchanged — and update the "Total:" step count line if present.

## Minor findings (non-blocking, fix while editing PLAN.md)

- **N-R2-1.** `sections/05-expl-docker-ci.md:45–46` still says doc-02/doc-03 re-review has "unchanged scope" — the r1 revision (sections/03:193–197, STATUS doc-02/03 row) expands that scope to the @646502d env-var surface. Strike "unchanged scope" or annotate "scope extended per r1 revision" to avoid a stale-scope reading.
- **N-R2-2.** `sections/05-expl-docker-ci.md:18` still conditions `execution-module.env.example` on "if feat-02 lands"; the r1 alignment block (lines 91–95) says env examples are unconditional where the var family is real, and `EXECUTION_MODULE_*` is parsed regardless of feat-02 (matrix-verified in r1). Drop the conditional wording.
- **N-R2-3.** verify-02 override (sections/05:81–82) says "depends on ALL landed amendment steps" without enumerating ids and is silent on pre-amendment deps (verify-01, doc-02/03 re-review verdicts). One line listing explicit depends_on ids would make the gate unambiguous for a fresh implementer; section 02's stale schema is otherwise adequately overridden.
- **N-R2-4.** STATUS.md old step table (lines 46–52) still shows doc-04a/04b/05 IMPLEMENTING and expl-01/docker-01 PENDING with no inline SUPERSEDED marker; the amendment table's "Superseded by amendment" line covers it, but marking the old rows would remove the last ambiguity. Optional.

## Spot-checks performed (passed)

- core `dev` = `646502d812da1601935c7b66a40591773a4ba72e`, `main` = `e9de3c89032e…` — matches core-01's premise.
- `core/interfaces/environment/LxSecretStoreInt.java` exists (core-01 acceptance target valid).
- `ModuleManager.getPreferredHttpClient()` at `core/core/ModuleManager.java:467` (feat-01 premise valid).
- `AdditionalSecrets_Loader.java:21` `setClient()` + `:103` usage confirmed (feat-01 delta real).
- core groupId `io.github.dp-3510` / artifactId `core` — matches core-01 `dependency:tree -Dincludes` syntax.

## Open questions

- Whether `git diff main dev` is truly empty (tree-equality) was taken on the planner's "verified 2026-12-18" note; I confirmed the commit ids but did not diff trees — low risk since core-01 builds `dev` regardless.
- The `mvn dependency:tree -Dincludes` acceptance assumes the snapshot resolves from `~/.m2`; fine post-`clean install`.

## Required before approval

1. Propagate the revision-block wave structure into `PLAN.md` "### New waves" (B-R2-1) — the only blocking item.
2. Apply minors N-R2-1..N-R2-4 opportunistically.

Another critique round is NOT strictly required if the orchestrator applies B-R2-1 verbatim (it is a mechanical propagation of already-approved section content); planner should still note the change in STATUS.md. If any wording beyond propagation is needed, one final confirmation pass is cheap.
