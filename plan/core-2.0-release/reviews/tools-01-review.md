# Review — tools-01 (tools/docs gate suite copy-adapt)

- Step: tools-01 — tools/docs gate suite copy-adapt
- Stage: N4 (implementation review, round 1)
- Date: 2026-12-18
- Reviewer: independent subagent reviewer

## Verdict: APPROVED

## Evidence inspected (all produced independently by reviewer)

1. **File inventory** — `ls tools/docs/` shows all 9 expected artifacts:
   `check-docs.sh`, `check-freshness.py`, `check-links.py`, `check-mermaid.mjs`,
   `list-md-files.sh`, `package.json`, `package-lock.json`,
   `puppeteer-config.json`, `README.md`, plus `node_modules/` populated
   (205 top-level entries; `.bin/markdownlint-cli2` and `.bin/mmdc` present).

2. **Diff vs core** (`/home/main/Projects/Repositories/own/sdks/core/tools/docs/`):
   - `package.json`: only `name` (`core-docs-checks`→`infra-plane-docs-checks`) and
     `description` differ; dependencies identical.
   - `package-lock.json`: byte-identical after stripping the two `name` fields —
     lockfile copied, not regenerated (consistent with `npm ci` staying in sync).
   - `puppeteer-config.json`: identical.
   - `check-docs.sh`, `check-links.py`, `check-freshness.py`,
     `check-mermaid.mjs`, `list-md-files.sh`, `README.md`: diffs are
     header/docstring/provenance adaptations only (infra-plane naming,
     tools-01 references, tmpdir prefix `infra-plane-docs-mermaid-`,
     freshness docstring rewording). No logic changes.

3. **Re-ran the gate myself**: `bash tools/docs/check-docs.sh` → **EXIT 0**
   (my own run, not reused evidence):
   - markdownlint-cli2 v0.24.2: 54 files, 0 issues.
   - check-links: OK, 54 files, 3 KNOWN-VIOLATION excluded
     (`README.md:91` → `docs/2.0.0/usage/rest-api.md`, `:111` →
     `docs/2.0.0/usage/README.md`, `:112` → `docs/2.0.0/components/README.md`).
   - check-mermaid: OK, 1 block.
   - check-freshness: OK, 17 files scanned, 25 exemptions, 0 warnings.

4. **Adaptation checks**:
   - `check-freshness.py:90` `REGISTRY_FILE = "docs/testing/guarantees-registry.md"` ✓
   - `check-freshness.py:72` `FROZEN_DIR_RE = ^docs/\d[^/]*/` covers `docs/2.0.0/`;
     `is_frozen` → exemption path verified in code (lines ~320-335): frozen pages
     skip footer requirement, malformed carried footer still violates. Spot-checked
     `docs/2.0.0/getting-started.md`, `docs/2.0.0/README.md`,
     `docs/2.0.0/arguments/mongodb/MONGO_DB_HOST.md` — none carry a footer and
     pass via the 25 exemptions. Sanity confirmed.
   - `list-md-files.sh:15` retains `grep -v '^orch/'` exclusion as guard ✓
   - `PLANNED_TARGETS` (check-links.py:41-45) entries verified legitimate:
     root `README.md` lines 91, 111, 112 link all three targets; `docs/2.0.0/usage/`
     and `docs/2.0.0/components/` confirmed absent (`ls docs/2.0.0/` shows only
     arguments/, getting-started.md, known-issues.md, migration.md,
     platform-support.md, README.md). KNOWN-VIOLATION mechanism is the honest
     choice since README.md is outside tools-01's write domain.

5. **`.gitignore`** — new "Doc-check tooling" section with `node_modules/` and
   `__pycache__/` (lines 47-48); `git check-ignore -v tools/docs/node_modules`
   matches `.gitignore:47`. (Other .gitignore hunks — `**/target/`, `.m2/`,
   `.env` — are from earlier steps; tools-01's section is present and correct.)

6. **Scope** — `git status`: `tools/` is a new untracked dir; `.github/workflows/ci.yml`
   diff shows only branch-trigger changes (`dev` added) from an earlier step —
   NO docs job added, consistent with spec (docs job folded into ci-01).
   `docs/2.0.0/**` modifications in the tree are from prior doc steps, not
   tools-01 (tools-01 claims zero docs fixes needed, and the freshness gate
   confirms footers already compliant). No commit made (working tree only).

## Findings

Blocking: none.

Non-blocking observations:

- `tools/docs/README.md` (~line 23) states "PLANNED_TARGETS set — currently
  empty (all evergreen doc directories exist)" but `check-links.py:41-45`
  actually contains 3 file-level entries (the planned `docs/2.0.0/usage/*` and
  `docs/2.0.0/components/README.md` pages). The README text also frames the
  mechanism as "planned top-level doc directories" while the current entries
  are version-scoped file pages. Cosmetic doc inaccuracy only — behavior is
  correct and the script header documents the entries accurately. May be
  worth a one-line touch-up in a later docs step, but does not block.
- `.gitignore` is a shared file accumulating changes from multiple steps;
  tools-01's hunk is correctly scoped and additive.

## Re-review required?

No. Acceptance criteria met: suite copy-adapted with correct adaptations,
`.gitignore` updated, local `check-docs.sh` green (verified independently),
freshness footers enforced on evergreen pages, ci.yml docs job correctly
deferred to ci-01 per spec.
