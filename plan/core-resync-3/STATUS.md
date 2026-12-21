# core-resync-3 — resync to core 9ed22a4

Branch: `dev` (public repo, dev-first; merge to `main` only after green dev CI + explicit user request).

## Delta

core `9a6d653` → `9ed22a4` (origin/dev tip): 4 commits, feature-additive.
- `dfe6bb8` per-module `*_IS_CUSTOM` flags in all 12 env module builders
  (`false` → module builds with pure defaults, ignoring its custom env vars;
  default `true`; invalid value fails the module build).
- `b25777f` core docs/env examples for the flags.
- `d8510f2`, `9ed22a4` merges.

Core env surface: **137 → 149 variables** (12 new `*_IS_CUSTOM`).

## Verification so far

- core built + installed @ `9ed22a4` (`mvn clean install -DskipTests -Djapicmp.skip=true`;
  japicmp baseline worktree was stale/broken — advisory plugin, skipped for local install).
- infra-plane `mvn clean verify` → BUILD SUCCESS, **110 tests, 0 failures** — zero src changes needed.

## Steps

| Step | Scope | Status | Review |
|------|-------|--------|--------|
| rs3-01 | env examples: add `*_IS_CUSTOM` vars to expl/ + docker/ env files covering each module family | DONE | APPROVED r2 (NETWORK_MODULE_IS_CUSTOM x3 + core-hash fix) |
| rs3-02 | docs: counts 137→149, pointer-table IS_CUSTOM coverage, TERMINAL_PROGRESS 8→9, semantics note, footers + docker/expl README tables | DONE | APPROVED (+README follow-up fixes verified) |
| verify | gates: mvn verify (110 tests PASS @ core 9ed22a4), check-docs.sh OK, compose config OK | DONE | — |

## New variables (12)

`MAIN_MODULE_IS_CUSTOM`, `DEBUGGING_MODULE_IS_CUSTOM`, `FILE_LOGGING_IS_CUSTOM`,
`PERFORMANCE_MODULE_IS_CUSTOM`, `PERF_MODULE_IS_CUSTOM`, `EXECUTION_MODULE_IS_CUSTOM`,
`ROOT_PROTECTION_IS_CUSTOM`, `SECURITY_MODULE_IS_CUSTOM`, `TERMINAL_PROGRESS_IS_CUSTOM`,
`NETWORK_MODULE_IS_CUSTOM`, `VAULT_MODULE_IS_CUSTOM`, `CLIENTS_MODULE_IS_CUSTOM`
