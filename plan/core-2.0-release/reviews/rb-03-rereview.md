# Review — rb-03 (round 2, re-review)

- Step: `rb-03` — Community and release docs rewrite
- Stage: docs
- Review round: 2 (re-review after round-1 CHANGES_REQUESTED)
- Date: 2026-12-15
- Reviewer: independent reviewer agent
- Verdict: **APPROVED**

## Evidence inspected

- Prior verdict: `reviews/rb-03-review.md` (round 1, two blocking findings).
- Implementation: uncommitted working-tree state of `README.md`, `CONTRIBUTING.md`, `SECURITY.md`, `RELEASING.md`, `CHANGELOG.md` in `/home/main/Projects/Repositories/own/apps/infra-plane`.
- References (read-only): `/home/main/Projects/Repositories/own/sdks/core` — `core/interfaces/LxSecretStoreInt.java`, `core/secrets/SecretManagerModule.java`, `core/core/ModuleManager.java`.
- Endpoint truth source: `infra-plane/src/main/java/io/github/dp3510/infra_plane/additional_modules/configs/EndPointConfigurations.java` (full read, lines 1-82) and `controllers/*.java` mapping scan.
- Verification commands run by reviewer (own evidence):
  - `git diff --check` → clean (exit 0). PASS.
  - `grep -rn "private" README.md CONTRIBUTING.md` → only `CONTRIBUTING.md:93` "private keys" inside the secrets prohibition. PASS.
  - `grep -n "2.0.0-beta-01" CHANGELOG.md RELEASING.md README.md` → present in all three (CHANGELOG:6, RELEASING:9/10/32/73/80/109, README:14/24). PASS.
  - `grep -rln "fetchAll\|FETCH_ALL\|fetch-all\|fetch_all" infra-plane/src/main/java` → empty; fetch-all genuinely absent in source. PASS.
  - `grep -rn "SecretManager\b\|core\.configs\|MongoDBConfgurations\|Configurations\|rb-config\|1\.5\.1" README.md CONTRIBUTING.md SECURITY.md RELEASING.md CHANGELOG.md` → hits only inside `CHANGELOG.md:12-35`, all of which describe the renames/removals themselves (accurate historical statements). No stale live references. PASS.

## Blocking findings from round 1 — resolution check

1. **`SECURITY.md` stale `SecretManager` reference — FIXED.** `SECURITY.md:60-62` now reads "the service loads remote secrets into memory through core's secret-store contract (`LxSecretStoreInt`, implemented by `SecretManagerModule`) as `char[]` values." Verified against core 2.0 source: `core/src/main/java/io/github/dp3510/core/interfaces/LxSecretStoreInt.java` exists; `core/secrets/SecretManagerModule.java:13` declares `implements LxSecretStoreInt`; `core/core/ModuleManager.java:333` returns `LxSecretStoreInt` from `getSecretManager()`. The claim is accurate. The old bare `SecretManager` name survives only in `CHANGELOG.md:18` as part of the rename statement "`SecretManager` became the `LxSecretStoreInt` contract" — correct.

2. **`fetch-many-by-id` wrongly generalized — FIXED.** `CHANGELOG.md:36-52` now lists the five removed routes explicitly and gives a per-surface replacement mapping: `/services` and `/tokens` keep only `fetch-by-id`; `/configs` and `/service-reports` keep `fetch-by-id` plus scoped `fetch-owned-by-id`/`/fetch-owned-list`; `/universal` keeps `fetch-by-id` and adds `fetch-many-by-id` (POST); and it states plainly "There is no general batch-read replacement for the removed `fetch-all` routes on `/services`, `/configs`, `/tokens`, or `/service-reports`." `README.md:28-31` scopes its claim identically ("`fetch-by-id` everywhere, plus `fetch-many-by-id` on `/universal` and `fetch-owned-*` on `/configs` and `/service-reports`").

   Independent cross-check against `EndPointConfigurations.java` + controller mappings:
   - `SERVICES_*`: reads are only `exist-by-id` + `fetch-by-id` (lines 15-16; controller confirms).
   - `TOKENS_*`: reads are `exist-by-id`, `fetch-by-id`, plus `approve-access-to-end-point` (lines 41-43; controller confirms).
   - `CONFIGS_*`: `exist-by-id`, `fetch-by-id`, `fetch-owned-by-id`, `fetch-owned-list` (lines 27-30; controller confirms).
   - `SERVICE_REPORTS_*`: `exist-by-id`, `fetch-by-id`, `fetch-owned-by-id`, `fetch-owned-list` (lines 53-56; controller confirms).
   - `UNIVERSAL_*`: `exist-by-id`, `exist-many-by-id`, `fetch-by-id`, `fetch-many-by-id` (`@PostMapping`, `Universal_Controller.java:76-77`), plus `place-many`/`replace-many-by-id`/`remove-many-by-id` (lines 67-81).
   - `UNIVERSAL_FETCH_MANY_BY_ID_END_POINT` is the only `*_FETCH_MANY_BY_ID_END_POINT` constant; `fetchManyById` exists only in `Universal_Service`/`Universal_RepositoryInt`/`Universal_RepositoryImpl`/`Universal_Controller`. The docs' per-surface claims match the code exactly.

## Acceptance criteria check (re-run)

1. `grep -rn "private" README.md CONTRIBUTING.md` → no private-repository/product claims. **PASS.**
2. `2.0.0-beta-01` present in CHANGELOG/RELEASING/README. **PASS.**
3. CHANGELOG `[2.0.0-beta-01]` section completeness — unchanged since round 1 PASS (core dep bump, `core.configs`→`core.modules` renames + env-var renames with migration.md pointer, file-logging session tree, infra-plane `*Configurations`→`*Module` renames + package dissolve, fetch-all removal now with accurate per-surface guidance). **PASS.**
4. RELEASING.md mirrors core structure — unchanged since round 1 PASS. **PASS.**
5. `git diff --check` clean; docs-only diff confined to the five rb-03 files. **PASS.**

## Findings

### Blocking

None.

### Non-blocking observations

- `CHANGELOG.md:47` says `/services` and `/tokens` "keep only `fetch-by-id`" in the replacement-reads context; both surfaces also retain `exist-by-id` (and tokens `approve-access-to-end-point`). Read in context — "replacement reads" for the removed list endpoints — the sentence is accurate (those are existence/utility endpoints, not data reads), but a maximally literal reader could quibble. Not blocking.
- Carried over from round 1 (unchanged, plan-consistent): README links to `docs/2.0.0/*` pages pending doc-01…doc-05; "TEMPORARILY" vs code's misspelled "TEMPORALY" marker; SECURITY.md "main branch" wording copied from core. All previously classified non-blocking.

## Re-review requirement

No further review pass required. Both blocking findings are verifiably resolved; all acceptance criteria re-verified with reviewer-produced evidence.
