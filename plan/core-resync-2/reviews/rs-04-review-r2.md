# rs-04 review r2 — docs parity for new core modules (fix verification)

- Step: rs-04 (N1, docs parity)
- Review round: 2 (focused re-review of the single CHANGES_REQUESTED finding)
- Date: 2026-12-18
- Verdict: **APPROVED**

## Scope of this pass

Round 1 (`reviews/rs-04-review.md`) verified everything except one blocking
finding: `docs/guides/getting-started.md` Phase-1 module enumeration omitted
`performance-tuning` (BASIC_MODULE_KEYS has 9 entries). This pass verifies only
that fix plus a no-scope-creep check on the docs diff.

## Evidence inspected (produced independently by reviewer)

1. **The fix** — `docs/guides/getting-started.md:70-72` now reads:
   `Phase-1 modules (main, debugging, file-logging, performance,
   performance-tuning, execution, root-protection, security, progress) always
   build`. All **9** names present, matching core
   `ModuleBuilderControllerModule.BASIC_MODULE_KEYS`
   (`core/core/src/main/java/io/github/dp3510/core/builders/ModuleBuilderControllerModule.java:55-65`:
   debugging, file-logging, main, performance, performance-tuning, execution,
   root-protection, security, progress). `performance-tuning` sits immediately
   after `performance`, preserving core's relative adjacency; the doc's
   pre-existing `main`-first display ordering is unchanged and was accepted in
   round 1. Sentence is grammatical; Phase-2 mention
   (`network-module`, `vault-module`, `clients-module`, `MAIN_MODULE_CORE_AUTO_START`
   default `false`) intact at lines 72-75.
2. **Same-omission cross-check** — the other enumerations rs-04 touched:
   - `docs/guides/configuration.md:61` Phase-1 breakdown covers
     `PERFORMANCE_MODULE_*`, `PERF_*` (35 vars) as a separate family from
     `PERFORMANCE_MODULE_*`'s sibling, plus added `SECURITY_TOKEN_*` (2) and
     `TERMINAL_PROGRESS_*` (8) bullets at lines 65-67. Count header says
     "Phase 1 — always parsed (93 variables)" at line 55.
   - `docs/reference/configuration/README.md` pointer table has a `PERF_*` | 35
     Phase-1 row and new `SECURITY_TOKEN_*` (2) / `TERMINAL_PROGRESS_*` (8)
     rows; the arithmetic `3 + 9 + 17 + 2 + 35 + 15 + 2 + 2 + 8 = 93` Phase-1,
     `10 + 4 + 26 = 40` Phase-2, `4` secrets → **137 total** is correct.
   - `docs/2.0.0/arguments/core/README.md` pointer table includes the
     `PERF_*` → `PerformanceTuningModule` row plus new security/progress rows.
   - No other Phase-1 module enumeration exists in docs (round-1 reviewer
     confirmed `docs/architecture/module-orientation.md` and
     `boot-sequence.md` do not enumerate core modules).
3. **`bash tools/docs/check-docs.sh`** (run by reviewer) → markdownlint 0
   issues (93 files), links OK, mermaid OK, freshness OK → **EXIT 0**.
4. **No sneaky diffs** — `git diff docs/` (working tree vs HEAD `c799704`)
   inspected in full: the only delta since round 1 is the `getting-started.md`
   `performance-tuning` insertion; all other docs changes are the rs-03/rs-04
   scope already approved or under review (env-example counts, pointer tables,
   `module-security.md` note). `git status` shows modifications only under
   `docs/`, `expl/`, `docker/` env examples, and `plan/` — **no `src/` changes**.

## Findings

### Blocking

None. The round-1 blocking finding is resolved exactly as prescribed.

### Non-blocking observations

- The doc enumeration order (`main` first, then debugging/file-logging) differs
  from `BASIC_MODULE_KEYS` declaration order, but this ordering predates rs-04,
  was implicitly accepted in round 1, and the requested fix (insert
  `performance-tuning` after `performance`) is satisfied verbatim.

## Verification commands run by reviewer

- `read` of `docs/guides/getting-started.md:55-94`, `docs/guides/configuration.md:40-89`, `docs/reference/configuration/README.md` diff hunks.
- `read` of core `ModuleBuilderControllerModule.java:40-79` (BASIC/ADDITIONAL module key lists).
- `git diff docs/` + `git status` in infra-plane — full docs diff inspected.
- `bash tools/docs/check-docs.sh` → EXIT 0.

## Re-review

Not required — fix verified, no remaining findings.
