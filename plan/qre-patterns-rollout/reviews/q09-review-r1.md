# Review — q09-fetchall-removal (round 1)

- Step: q09-fetchall-removal
- Stage: implementation
- Review round: r1
- Date: 2026-12-13
- Verdict: **APPROVED**

## Evidence inspected

Acceptance greps re-run by reviewer (not reused from implementer report):

- `grep -rn "fetchAll\|FETCH_ALL\|fetch-all" infra-plane/src` → 0 hits (exit 1).
- `grep -rn "fetchAll\|FETCH_ALL\|fetch-all"` on SDK `infra-plane-integration-sdk/src` → 0 hits (exit 1).
- Repo-wide grep in infra-plane excluding `plan/` → only `CHANGELOG.md` mentions remain.
- Consumer sweep: `grep -rni "fetchall|fetch-all|FETCH_ALL"` over `quant-research-engine`, `market-data-collector`, `feature-engine` Java sources → 0 hits; zero callers inside infra-plane `src` (incl. `src/test`).

Diffs inspected:

- SDK `git diff` (whole SDK working tree): exactly one file,
  `configs/EndPointConfigurations.java`, 6 deletions — the five
  `*_FETCH_ALL_END_POINT` constants plus one blank line. No adapter/builder
  referenced them (zero `FETCH_ALL` hits in SDK src).
- infra-plane `additional_modules/configs/EndPointConfigurations.java`: all five
  `*_FETCH_ALL_END_POINT` constants removed, nothing else touched.
- `controllers/Universal_Controller.java`: `@GetMapping` fetchAll method deleted;
  `GetMapping` import correctly pruned (no other GET mapping remains — verified
  by grep, all remaining mappings are Post/Put). q06 hash-sweep hunks coexist in
  the same file (cumulative uncommitted diff) — expected, not q09 scope.
- `controllers/Services_Controller.java`, `repositories/interfaces/Services_RepositoryInt.java`:
  fetchAll method/decl + now-unused `java.util.List` import removed; remaining
  imports verified still used.
- `services/Universal_Service.java`: `fetchAll` pass-through deleted cleanly.
- `repositories/interfaces/Universal_RepositoryInt.java`: `fetchAll` decl deleted.
- `repositories/implementations/Universal_RepositoryImpl.java`: `fetchAll` body
  deleted; **all 5 `BatchingSupport.chunkRanges` call sites intact** (lines 86,
  149, 210, 280, 342) — q04 work untouched.
- Import hygiene spot-check across all touched files: `List`/`ArrayList`/`Map`
  imports remain only where still used (e.g. `Configs_RepositoryImpl` keeps
  `Map` for `get("content", Map.class)`); files with zero remaining uses have no
  stale `java.util` imports.
- `CHANGELOG.md`: `### Removed` breaking-change entry names all five routes
  (`/infra-plane/{services,configs,tokens,service-reports,universal}/fetch-all`),
  states they now return 404, describes the deleted vertical surface, and gives
  migration guidance (per-id / fetch-owned reads). Route paths verified against
  `EndPointConfigurations` root constants — accurate.

Reviewer-produced build evidence (re-run, not reused):

- `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS**,
  Tests run: 2, Failures: 0 (TestInfrastructureSmokeTest), jar repackaged.
- `mvn -B -ntp -f infra-plane-integration-sdk/infra-plane-integration-sdk/pom.xml clean verify`
  → **BUILD SUCCESS**, Tests run: 38, Failures: 0.

## Findings

None blocking.

## Non-blocking observations

- Live 404 smoke (`GET .../fetch-all` → 404 on all five route groups) was not run —
  requires a booted server + Mongo; deferred to operator/CI per plan §11 manual
  checklist. Recorded in implementer report; acceptable.
- infra-plane `git diff` is cumulative across q01–q10 (nothing committed yet), so
  per-step isolation relies on hunk inspection; all fetchAll-related hunks verified
  clean and no unrelated deletions detected in the touched files.
- Domain controllers keep wildcard `org.springframework.web.bind.annotation.*`
  imports (pre-existing style), so unused-import pruning there is moot.

## Another review pass required?

No. Step is approved; proceed to remaining pipeline steps (q08 pending, then
publication per plan §12 to `dev`).
