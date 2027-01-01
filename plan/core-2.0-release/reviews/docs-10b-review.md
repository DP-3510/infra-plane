# Review — docs-10b (docs/2.0.0 reconciliation + usage/components + development/testing)

- **Step:** docs-10b (stage: docs parity, initiative `core-2.0-release`)
- **Review round:** r1
- **Date:** 2026-12-18
- **Verdict: APPROVED**

## Evidence inspected

New/changed artifacts read in full:

- `docs/2.0.0/usage/README.md`, `docs/2.0.0/usage/rest-api.md`, `docs/2.0.0/components/README.md`
- `docs/development/onboarding.md`, `versioning.md`, `maintenance.md`
- `docs/testing/guarantees-registry.md`
- Reconciled: `docs/2.0.0/{README,getting-started,migration,known-issues,platform-support}.md`, `docs/2.0.0/arguments/core/README.md`, `docs/2.0.0/arguments/mongodb/MONGO_DB_USE.md`, `docs/2.0.0/arguments/secrets/ADDITIONAL_VAULT_SECRET_PATH.md`
- Indexes: `docs/README.md`, `docs/development/README.md`, `docs/testing/README.md`, `docs/MIGRATION_MAP.md`
- `tools/docs/check-links.py` (`PLANNED_TARGETS = {}` — empty)
- Spec: `plan/core-2.0-release/sections/04-docs-parity.md` docs-10b block + tightened acceptances

Commands run by reviewer (own evidence, not reused):

- `bash tools/docs/check-docs.sh` → **EXIT 0**: markdownlint 90 files 0 issues; check-links OK (90 files, **0 KNOWN-VIOLATION** — confirms emptying `PLANNED_TARGETS` is correct, all 3 former planned targets now exist and resolve); check-mermaid OK (16 blocks); check-freshness OK (50 scanned, 28 exemptions, 0 warnings).
- Endpoint enumeration: grep of all `@GetMapping/@PostMapping/@PutMapping/@DeleteMapping` across the 6 controllers → **37 endpoints** (Base 1, Services 5, Configs 7, Tokens 6, ServiceReports 8, Universal 10) — matches rest-api.md and docs-09a's `api/interfaces/endpoints.md`. Zero `fetch-all`/`FETCH_ALL` symbols remain in `src/main`.
- `grep -c "@Test"` over `infra-plane/src/test` → **109** test methods (matches feat-03 verify "Tests run: 109"); 19 `*Test.java` classes + fakes + 2 `@JCStressTest` classes under `jcstress/`.
- `git status`/`find -newermt`: newest `src/main` file mtime 08:21, newest `src/test` 08:33 (feat-05 jcstress, still IMPLEMENTING per STATUS); all docs-10b pages written 08:34–08:36 — **no src/ changes attributable to this step**; the 62 modified/renamed src paths in `git status` belong to earlier uncommitted initiative steps.
- Stale-term sweep: `grep -rniE "additional_modules|Configurations|GPL" docs/2.0.0/` → **zero hits**; `planned|not yet|deferred|todo` → only honest hits (`known-issues.md` release-publication note, `migration.md` "no longer needed").

## Spot-checked claims (17, all verified against source)

1. **`/status` HTTP 500 caveat** — `services/Base_Service.java:13` dereferences `ModuleManager.getNetworkModule().APP_PORT`; `CoreStarterModule.java:157-166` early-returns before `buildAdditionalModules` when `MAIN_MODULE_CORE_AUTO_START=false` (default per `MainModuleBuilder.java:28`) → `getNetworkModule()` null → NPE → 500. `getMainModule()` is seeded earlier so the NPE is specifically the network-module deref, exactly as documented.
2. **Port rule** — core `SslSetterModule.java:20-23` null-guards `networkModule` and returns before `factory.setPort(networkModule.APP_PORT)` (:65); `MAIN_MODULE_APP_PORT` is parsed in `NetworkModuleBuilder.java:63`. Docs' "server.port default when auto-start=false, APP_PORT when true" is exact.
3. **`/infra-plane` root** — `EndPointModule.ROOT_END_POINT = "/infra-plane"` (:9); no context path.
4. **Auth headers** — `Request-Maker-Id`/`Auth-Clear-Key` on every secured endpoint (e.g. `Tokens_Controller.java:35-36`); `AuthHashSupport.hashAuthClearKey`/`hashHeaderValue` exist in `tools/AuthHashSupport.java:16,34`.
5. **Tokens `id` header + approve hashing** — `@RequestHeader("id")` on exist/fetch/replace/remove (:38,51,…); `approveAccessToEndPoint` takes `Token-Owner` + `Id` headers and hashes `Id` via `hashHeaderValue` (:101-118). Doc wording exact.
6. **fetch-all removal** — no fetch-all mappings in any controller; migration/rest-api claims true.
7. **Saved-entity workloads** — `SavedEntitiesReloadWorkload.java:43` `saved-<key>-reload`, `SavedEntitiesPurgeWorkload.java:64` `saved-<key>-purge`; `SavedEntitiesExecutor.java:49-50` `ENGINE_LOCK` + `RunResultCollector`, :234 COMPLETED-only success. Migration.md's corrected "workloads DO register" claim is true (feat-02b landed).
8. **16 terminal commands** — `L1CommandSetter.java:63-176`: 1 `replaceCommand("$ help")` + 5 `ls-*` + 5 `rl-*` + 5 `pg-*`.
9. **Perf module defaults** — `InfraPlanePerformanceModule.java:53-55`: 600000 / 10000 / 1000; builder key `infra-plane-performance` at `L2DataLoadController.java:22`.
10. **CI job list** — `.github/workflows/ci.yml`: jobs `verify` (:18), `docs` (:65), `vulnerability-scan` (:92), all `ubuntu-latest`, Temurin 21, Node `22` (:78). platform-support.md and onboarding.md match.
11. **Build claims** — no root `pom.xml`; enforcer `[21,22)`/`[3.8,)` (pom.xml:151-156); `-Xlint:all -Werror` (:180-181); jacoco plugin (:216-217); no `excludedGroups`/`@Tag` gating; `-Pjcstress` profile present (:243+) driving `org.openjdk.jcstress.Main`.
12. **Loader gating vs per-var pages** — `MongoDBModule_EnvLoader.java:40-42` `MONGO_DB_USE` required/no-default; `AdditionalVaultSecrets_EnvLoader.java:45-48` `VAULT_USE && MONGO_DB_AUTH` gate; `MongoDBSecrets_EnvLoader.java:90-93` vault-on/auth-off skips; `MONGO_DB_USE.md` "all-or-nothing, no default" and `ADDITIONAL_VAULT_SECRET_PATH.md` gating/char[]/self-removal claims all match.
13. **Boot milestones** — `<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>` / `... LAYER LOGS ENDS HERE ===>` verbatim at `L2AppStarterImpl.java:52,77`.
14. **Core dependency coordinate** — `io.github.dp-3510:core` in pom (:88); `mongodb-driver-sync` (:104).
15. **ServiceReports `fetchOwnedList` quirk** — `ServiceReports_Service.java:135-155` falls through to `ProcessingResult.error(SECURITY,"Access denied.")` (:154) — documented accurately in rest-api.md.
16. **MongoDBSetter existence-check-no-create** — `listCollectionNames` (:166) + error "doesn`t exist" (:178); platform-support claim verified.
17. **Guarantees-registry honesty** — no overclaim: HTTP authz, repository BSON, REST wire contract, command registry, and secrets-wipe rows are all honestly `partial`/listed under "Known coverage gaps"; `covered` rows map to real test classes whose method names match the described scenarios (`SavedEntitiesBoundsTest` 3 tests: size-bound/`-1` escape/TTL boundary; `SavedEntitiesExecutorEngineTest` 8 tests incl. FAILED/CANCELLED/cross-store serialization). jcstress rows correctly marked `partial`/"in flight, feat-05" (STATUS: feat-05 IMPLEMENTING; classes exist in tree, opt-in profile only).

## Acceptance criteria (spec docs-10b + tightened acceptances)

- onboarding/versioning/maintenance + testing/README + guarantees-registry: **created** ✓
- docs/2.0.0 dead-link reconciliation, no dangling links at end state: **achieved** — check-links 0 violations, `PLANNED_TARGETS` correctly emptied ✓
- `Last verified` footers on new evergreen pages: all carry `**Last verified:** 2.0.0-beta-01 — 2026-12-18` ✓ (docs/2.0.0 exempt per freshness rules)
- Reviewer spot-check ≥5 claims/page: exceeded (17 claims across the step's pages) ✓
- `check-docs.sh` green: reproduced by reviewer, EXIT 0 ✓
- No src/ changes by this step: confirmed via mtimes/git status ✓

## Non-blocking observations (do NOT hold the step)

1. **Root `README.md:91`** calls `docs/2.0.0/usage/rest-api.md` "the full endpoint reference." rest-api.md is explicitly a contract *summary* that delegates per-endpoint tables to the canonical evergreen `docs/api/interfaces/endpoints.md`. The link resolves and the page self-describes correctly, so a reader is not misled after one click — but "full endpoint reference" overstates it. README.md is outside this step's write domain; recommend a one-line wording fix in a future docs touch (e.g. "the REST API contract summary; canonical per-endpoint tables in docs/api/interfaces/endpoints.md").
2. **`CHANGELOG.md:67-68`** claims `docs/2.0.0/` covers "usage, integration, components, and the REST API reference." There is no `docs/2.0.0/integration/` directory (integration entry points are covered inside `usage/README.md` + evergreen `guides/integration/`), and rest-api.md is a summary, not a full reference. Loose but defensible historical wording; CHANGELOG is outside the step's domain. Same recommendation: minor wording correction when next touched.
3. **Onboarding §3** says "`clean verify` runs everything under `infra-plane/src/test/java`" — strictly, the two `@JCStressTest` classes under `jcstress/` are not Surefire tests (driven by `org.openjdk.jcstress.Main` via `-Pjcstress` only). §4 documents the profile correctly, so this is a cosmetic imprecision, not a defect.
4. **guarantees-registry jcstress rows** say "in flight, feat-05" — accurate today (feat-05 IMPLEMENTING), but when feat-05 completes the `partial` statuses and "in flight" annotations should be re-verified/upgraded per the registry's own audit rules. Flag for the feat-05 close-out or next quarterly audit.

## Follow-up review required?

No — APPROVED as-is. The non-blocking items are outside the step's write domain or cosmetic; they can ride a later docs touch or the quarterly audit.
