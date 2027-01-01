# Review — ci-01 (CI parity)

- **Step:** ci-01
- **Stage:** N5
- **Review round:** r1
- **Date:** 2026-12-18
- **Reviewer:** independent (this session)
- **Verdict:** **APPROVED**

## Evidence inspected

Files read in full:
- `.github/workflows/ci.yml` (infra-plane, 132 lines)
- `sdks/core/.github/workflows/ci.yml` (core reference, 164 lines — read-only ecosystem evidence)
- `plan/core-2.0-release/sections/04-docs-parity.md` lines 123–132 + r1 block lines 186–191
- `plan/core-2.0-release/STATUS.md` (implementer note ci-01, row N5)

Commands run (reviewer-produced):
- `python3 -c "import yaml; yaml.safe_load(open('.github/workflows/ci.yml'))"` → parses OK; jobs = `[verify, docs, vulnerability-scan]`; `on:` = push/PR `[main, dev]` + schedule `0 5 * * 1` + workflow_dispatch. (`on` key reads as `True` under YAML 1.1 — cosmetic only, GitHub parses correctly.)
- `grep -oP 'uses: \S+'` on both ci.yml files → infra-plane has exactly 5 unique `uses:` refs; all 5 SHAs byte-identical to core's pins:
  - `actions/checkout@11d5960a326750d5838078e36cf38b85af677262` (v4)
  - `actions/setup-java@cf277c60eb25467037889841efdb72551f06f6c3` (v4)
  - `actions/setup-node@49933ea5288caeca8642d1e84afbd3f7d6820020` (v4)
  - `actions/upload-artifact@ea165f8d65b6e75b540449e92b4886f43607fa02` (v4)
  - `aquasecurity/trivy-action@ed142fd0673e97e23eac54620cfb913e5ce36c25` (v0.36.0)
- `ls tools/docs/` + `ls tools/docs/package.json tools/docs/package-lock.json tools/docs/check-docs.sh` → all present.
- `ls infra-plane/pom.xml` → present; `ls pom.xml` at repo root → absent, so `-f ./infra-plane/pom.xml` is the correct module path (mirrors core's `-f core/pom.xml` with repo-dir name substituted).
- `grep -c 'security-scan' infra-plane/pom.xml` → **0** — confirms OWASP dependency-check lane genuinely out of scope; Trivy-only per spec r1 line 189.
- `git diff --stat -- .github/workflows/ci.yml` → 77 insertions, 9 deletions; `git status` shows the initiative-wide dirty tree but this step's diff is confined to ci.yml (implementer touched no other file; STATUS.md update is pipeline bookkeeping).

## Acceptance criteria check (sections/04-docs-parity.md ci-01 + r1)

1. **`docs` job from tools-01** — ✅ Present: checkout → setup-node node 22 → `npm ci --prefix tools/docs` → `bash tools/docs/check-docs.sh`; `if: github.event_name != 'schedule'` so it skips the weekly schedule like core; all referenced paths exist.
2. **`vulnerability-scan` adapted from core** — ✅ Trivy-only per r1 (spec explicitly: "OWASP lane explicitly out of scope, documented in ci.yml comment"). Config sane: `scan-type: fs`, `scanners: vuln`, `severity: HIGH,CRITICAL`, `vuln-type: os,library`, `ignore-unfixed: true` (matches core's threshold rationale CVSS≥7), `exit-code` expression `${{ github.event_name != 'pull_request' && '1' || '0' }}` → fails on push/schedule/dispatch, report-only on PR. `timeout-minutes: 60` retained.
3. **Weekly cron + dispatch** — ✅ `cron: '0 5 * * 1'` (Mondays 05:00 UTC, identical to core), `workflow_dispatch` present.
4. **SHA pinning** — ✅ every `uses:` pinned to the exact commit SHA core pins; tags appear only as trailing comments (`# v4`, `# v0.36.0`).
5. **`verify` job kept** — ✅ unchanged maven invocation `mvn -B -ntp -f ./infra-plane/pom.xml clean verify`, jacoco artifact path `./infra-plane/target/site/jacoco/` correctly adapted, whitespace-check step and `fetch-depth: 0` preserved, job name `Verify infra-plane`.
6. **Job structure mirrors core** — ✅ side-by-side diff shows identical job/step skeleton; differences are repo-name/path substitutions (`infra-plane` vs `core`) and the intentionally removed OWASP steps (comment documents why). `verify`/`docs` carry `if: != 'schedule'` matching core's D27 pattern.
7. **Triggers** — ✅ push+PR to `main`/`dev`, schedule, dispatch; trailing comment explains scope.
8. **YAML validity** — ✅ `yaml.safe_load` clean.

## Findings

Blocking: **none.**

Non-blocking observations:
- The verify job's `git diff --check` (bare, no range) on PR events checks the merge checkout working tree; identical to core's behavior — parity is the goal, so not a defect here.
- `on:` is an unquoted YAML key; PyYAML 1.1 reads it as boolean `True`, but GitHub Actions handles it correctly and core uses the same style — consistent.
- actionlint was not run by implementer (not installed); YAML-level review + SHA parity was sufficient for this step.

## Follow-up

No further review pass required for ci-01. Downstream verify-02 (amendment schema) may exercise `check-docs.sh`/compose paths independently.
