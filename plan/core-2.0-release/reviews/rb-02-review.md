# Review — rb-02 (round 1)

- Step: rb-02 — Root OSS files and `.github` parity
- Stage: implementation
- Review round: 1
- Date: 2026-12-15
- Verdict: **APPROVED**

## Evidence inspected

Acceptance criteria re-run independently by reviewer (not reused from implementer):

1. `test -f AGENTS.md && test -f NOTICE && grep -q "dev" AGENTS.md` → exit 0. **PASS**
2. `grep -n "branches: \[main, dev\]" .github/workflows/ci.yml` → line 5 (`push`) and line 7 (`pull_request`); `workflow_dispatch` retained. Footer comment block rewritten to describe main+dev scope and the `infra-plane/pom.xml` verify command (old footer incorrectly documented main-only scope and is now accurate). **PASS**
3. `grep -n "infra-plane/pom.xml" .github/PULL_REQUEST_TEMPLATE.md` → line 22; `grep -n -- "-f core/pom.xml"` → absent. **PASS**
4. `grep -n "2.0.0-beta-01-SNAPSHOT" .github/ISSUE_TEMPLATE/*.yml` → bug_report.yml:20,44; feature_request.yml:16,40. `grep -rn "1.5.1-beta-01-SNAPSHOT" .github/` → empty. **PASS**
5. `git diff --check` → clean (exit 0). **PASS**

Additional checks performed by reviewer:

- `AGENTS.md` (infra-plane, 7 lines) is verbatim-identical to `sdks/core/AGENTS.md` except the repo name `DP-3510/core` → `DP-3510/infra-plane`. Correctly mirrors the dev-first GPLv2 rule per §A. Plan §A explicitly sanctions "PUBLIC under GPLv2" wording while the repo is still private ("applies once repo goes public; harmless while private").
- `NOTICE` matches §A spec exactly: `DP-3510 infra-plane` / `Copyright 2026 Dmytro Pylypenko` + the same license sentence as `sdks/core/NOTICE` (`DP-3510 Core`).
- `.gitignore` diff reviewed: added `**/target/`, `.m2/`, `.env`, `*.env`, `*.env.*`, `!*.env.example`, `plan/` retained; `.idea/`/`*.iml`/`*.iws` kept per §A (intentional divergence from core, documented). Verified ignore semantics in a scratch repo: `git status --ignored` shows `.env`, `foo.env`, `foo.env.local` ignored (`!!`) while `foo.env.example` stays untracked (`??`) — the `!*.env.example` negation works. Tracked `expl/environment/infra-plane-performance.env.example` is not ignored.
- Full diffs of all six rb-02 touch files inspected (`git diff` on `.gitignore`, `ci.yml`, `PULL_REQUEST_TEMPLATE.md`, both issue templates). Issue-template changes go slightly beyond a pure version bump (ids `core_version`/`core_line` → `infra_plane_*`, labels/placeholders de-core-ified, env-key placeholders → real infra-plane vars `MONGO_DB_USE`/`MONGO_DB_HOST`); this is consistent with §A's parity goal and is logged in STATUS.md deviation log. YAML structure preserved.
- Scope check: `git status` shows other modified files (README/CONTRIBUTING/SECURITY/RELEASING/CHANGELOG, `infra-plane/pom.xml`, `InfraPlaneVersion.java`, `src/main/resources/`) — these belong to parallel Wave-1 steps rb-03/rb-04 per PLAN.md §10, not rb-02 scope creep. rb-02's own diffs contain only the six declared touch files.
- English quality in AGENTS.md/NOTICE/ci.yml footer/templates: clean, no grammar issues.

## Findings

None blocking.

## Non-blocking observations

1. `sdks/core/.github/workflows/ci.yml` itself still carries the stale footer comment claiming main-only trigger scope while its triggers include `dev` — an upstream inconsistency in core, not an infra-plane defect. infra-plane's rewritten footer is the correct version.
2. `AGENTS.md` states the repo "is PUBLIC under GPLv2" while it is currently private; per §A this is intentional and harmless, but a reader could briefly misread the current state.

## Follow-up

No further review pass required for rb-02. Step is ready to be marked DONE pending orchestrator acceptance.
