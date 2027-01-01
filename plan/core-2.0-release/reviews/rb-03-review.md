# Review — rb-03 (round 1)

- Step: `rb-03` — Community and release docs rewrite
- Stage: docs
- Review round: 1
- Date: 2026-12-15
- Reviewer: independent reviewer agent
- Verdict: **CHANGES_REQUESTED**

## Evidence inspected

- Plan/spec: `plan/core-2.0-release/PLAN.md`, `sections/01-repo-build-code.md` §A + Step rb-03 schema (acceptance criteria), `STATUS.md` implementer notes.
- Implementation: uncommitted working-tree diffs of `README.md`, `CONTRIBUTING.md`, `SECURITY.md`, `RELEASING.md`, `CHANGELOG.md` (492 insertions, 48 deletions; docs-only).
- References (read-only): `/home/main/Projects/Repositories/own/sdks/core/{README,CONTRIBUTING,SECURITY,RELEASING,CHANGELOG}.md`, core `LxSecretStoreInt.java`, `ModuleManager.java`, `EndPointModule.java` of `infra-plane-integration-sdk`.
- Verification commands run by reviewer (own evidence):
  - `grep -rn "private" README.md CONTRIBUTING.md` → only `CONTRIBUTING.md:93` "private keys" inside the secrets prohibition. PASS.
  - `grep -n "2.0.0-beta-01" CHANGELOG.md RELEASING.md README.md` → present in all three. PASS.
  - `git diff --check` → clean (exit 0). PASS.
  - `grep -rln "fetch-all\|fetchAll\|FETCH_ALL" infra-plane/src` → empty; `git grep` on `HEAD` shows fetch-all only in old CHANGELOG → removal is genuinely carried-forward at `HEAD` (`e770435`). PASS.
  - Endpoint/command/env cross-checks against `infra-plane/src/main/java`: `ROOT_END_POINT = "/infra-plane"` (`EndPointConfigurations.java:9`), commands `$ ls-*`/`$ rl-*`/`$ pg-*` in `L1CommandSetter.java:29-53`, env families `MONGO_DB_*`, `ADDITIONAL_VAULT_*`, `INFRA_PLANE_*`, `*_COLLECTION_NAME`, `INFRASTRUCTURE_DATA_BASE_NAME` all verified present.
  - `infra-plane/pom.xml:11` → `spring-boot-starter-parent` `4.2.0` (README claim correct); `:17` → `2.0.0-beta-01-SNAPSHOT`; core dep still `1.5.1-beta-01-SNAPSHOT` (rb-04 scope, correct).
  - `Universal_Controller.java:23` carries the "TEMPORALY NO SECURE LAYERS" marker (plan OQ-6).
  - `git status` shows many other modified/untracked files, but they belong to parallel steps rb-02/rb-04 (AGENTS.md, NOTICE, .github/*, pom machinery, InfraPlaneVersion) — the five rb-03 files contain docs-only changes. No unrelated files attributable to rb-03.

## Acceptance criteria check

1. `grep -rn "private" README.md CONTRIBUTING.md` → no private-repository/product claims. **PASS.**
2. `2.0.0-beta-01` present in CHANGELOG/RELEASING/README. **PASS.**
3. CHANGELOG `[2.0.0-beta-01]` section lists all required items: core dep bump (lines 12-15), `core.configs`→`core.modules` renames + env-var renames with pointer to core migration.md (16-26), file-logging session tree (27-30), infra-plane `*Configurations`→`*Module` renames + package dissolve (31-35), carried-forward fetch-all removal (36-47). **PASS** (but see Finding 2 — the fetch-all migration guidance is inaccurate).
4. RELEASING.md mirrors `sdks/core/RELEASING.md` structure: same eight sections, six numbered maintainer prerequisites (namespace, GPG key, key distribution, Central token, credential storage, versioning decision), `-Prelease -Dgpg.skip=true clean verify` validation with artifact `test -f` checks, artifact-content checklist correctly adapted for a Spring Boot fat JAR (no `Automatic-Module-Name`, with justification). **PASS.**

## Findings (ordered by severity)

### Blocking

1. **`SECURITY.md:60` references a class that no longer exists in core 2.0.** The line reads "The service loads remote secrets into memory through core's `SecretManager` as `char[]` values." Core 2.0 removed `core.secrets.SecretManager`; the contract is now `LxSecretStoreInt` (`core/interfaces/LxSecretStoreInt.java`, `char[]`-based — verified) with `SecretManagerModule` as the implementation, and `ModuleManager.getSecretManager()` returns `LxSecretStoreInt` (`core/core/ModuleManager.java:333`). This contradicts the same change set's own `CHANGELOG.md:18` ("`SecretManager` became the `LxSecretStoreInt` contract"). Fix: reword to the `LxSecretStoreInt` contract / `SecretManagerModule` (or drop the class name, as core's SECURITY.md does — it says only "Core loads secrets into memory as `char[]` values").

2. **`CHANGELOG.md:47` and `README.md:30` present `fetch-many-by-id` as a general replacement for the removed `fetch-all` endpoints, but it exists only on the `/infra-plane/universal` surface.** `EndPointConfigurations.java` defines `UNIVERSAL_FETCH_MANY_BY_ID_END_POINT` (line 72) and the SDK `EndPointModule.java:32` mirrors it; services, configs, tokens, and service-reports have only `fetch-by-id` and `fetch-owned-*` — no `fetch-many-by-id`. A client of `GET /infra-plane/services/fetch-all` (one of the five removed routes) therefore has no `fetch-many-by-id` migration target, so the breaking-change guidance "Clients must migrate to per-id (`fetch-by-id` / `fetch-many-by-id`) or scoped (`fetch-owned-*`) reads" is misleading for four of the five removed routes. Fix: scope the claim — e.g. "per-id (`fetch-by-id`, plus `fetch-many-by-id` on `/universal`) or scoped (`fetch-owned-*`) reads" — or state plainly that batch reads are only available via the universal entity surface.

### Non-blocking observations

- `README.md` links to `docs/2.0.0/{README,migration,arguments/usage,rest-api}.md` pages that do not exist yet (doc-01…doc-05 are pending steps). This is plan-consistent forward referencing and will resolve by `pub-01`, but intermediate dev commits will contain dead doc links.
- Docs quote the controller marker as "TEMPORARILY NO SECURE LAYERS"; the actual code comment is misspelled "TEMPORALY NO SECURE LAYERS" (`Universal_Controller.java:23`). Normalizing in prose is fine; noted only so a grep-verification of the marker text is not expected to match.
- `SECURITY.md:6` says fixes are applied to "the current `main` branch, which is the active development line" — copied verbatim from core's SECURITY.md; consistent with the reference even though infra-plane's dev-first rule puts work on `dev`. Not a defect introduced by this step.
- `CONTRIBUTING.md:4` "nested Maven project in `infra-plane/`" mirrors core's "nested Maven project in `core/`" phrasing; there is no root aggregator pom in either repo — consistent with the reference, harmless.

## Re-review requirement

Yes — after the two blocking fixes, a short re-review pass is required (docs-only change; the acceptance greps can be re-run quickly).
